import React, { useState, useMemo, useEffect } from 'react';
import type { Item } from '../types';
import { X, ShieldCheck, AlertCircle, CheckCircle2, HelpCircle, Sparkles, UserCheck, Lock } from 'lucide-react';
import { apiClient } from '../api/client';

interface ClaimModalProps {
  isOpen: boolean;
  onClose: () => void;
  targetItem: Item | null;
  initialMatchedLostItemId?: number;
  currentUserEmail: string;
  userLostReports: Item[];
  onClaimSubmitted: () => void;
}

interface QuestionConfig {
  id: string;
  label: string;
  placeholder: string;
  required: boolean;
  type?: 'text' | 'textarea';
}

export const ClaimModal: React.FC<ClaimModalProps> = ({
  isOpen,
  onClose,
  targetItem,
  initialMatchedLostItemId,
  currentUserEmail,
  userLostReports,
  onClaimSubmitted
}) => {
  const [claimantName, setClaimantName] = useState(currentUserEmail.split('@')[0].replace('.', ' '));
  const [claimantPhone, setClaimantPhone] = useState('+1 (555) 019-2834');
  const [linkedLostItemId, setLinkedLostItemId] = useState<number | undefined>(
    initialMatchedLostItemId ?? (userLostReports.length > 0 ? userLostReports[0].id : undefined)
  );
  const [answers, setAnswers] = useState<Record<string, string>>({});
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [successMsg, setSuccessMsg] = useState('');

  useEffect(() => {
    if (isOpen && targetItem) {
      setClaimantName(currentUserEmail.split('@')[0].replace('.', ' '));
      setLinkedLostItemId(initialMatchedLostItemId ?? (userLostReports.length > 0 ? userLostReports[0].id : undefined));
      setAnswers({});
      setErrorMsg('');
      setSuccessMsg('');
    }
  }, [isOpen, targetItem?.id, initialMatchedLostItemId, currentUserEmail, userLostReports]);

  // A person who reported the item as FOUND cannot claim it
  const isFounder = Boolean(
    targetItem &&
    targetItem.type === 'FOUND' &&
    targetItem.reporterEmail &&
    currentUserEmail &&
    targetItem.reporterEmail.toLowerCase() === currentUserEmail.toLowerCase()
  );

  // Determine category-specific + universal questions
  const { categoryLabel, questions } = useMemo(() => {
    const cat = (targetItem?.category || '').toLowerCase();
    const name = (targetItem?.name || '').toLowerCase();

    // Universal questions that apply to every item
    const qLastSeen: QuestionConfig = {
      id: 'last_seen',
      label: 'Where and approximately when did you last have the item? *',
      placeholder: 'e.g. "Central Library 2nd floor cubicle around 3:30 PM on Tuesday"',
      required: true,
      type: 'text'
    };

    const qUniqueMark: QuestionConfig = {
      id: 'unique_mark',
      label: 'Describe a unique feature, scratch, or private mark *',
      placeholder: 'e.g. "Small hairline scratch on bottom left, peeling corner on sticker..."',
      required: true,
      type: 'textarea'
    };

    const qAttachedInside: QuestionConfig = {
      id: 'attached_inside',
      label: 'What was attached to or inside the item? *',
      placeholder: 'e.g. "Attached blue mini carabiner, headphone dongle inside pouch..."',
      required: true,
      type: 'text'
    };

    const qOtherSecret: QuestionConfig = {
      id: 'other_secret',
      label: 'Any other confidential detail only the true owner would know?',
      placeholder: 'e.g. "Serial number fragment, university membership sticker, private note..."',
      required: false,
      type: 'text'
    };

    // Category 1: Phone / Electronics
    if (cat.includes('elect') || name.includes('phone') || name.includes('laptop') || name.includes('airpod') || name.includes('earbud') || name.includes('macbook') || name.includes('ipad')) {
      return {
        categoryLabel: 'Electronics & Mobile Device',
        questions: [
          qLastSeen,
          {
            id: 'device_model',
            label: 'Exact device model, brand, and color *',
            placeholder: 'e.g. "iPhone 14 Pro 128GB in Deep Purple" or "Dell XPS 13 Silver"',
            required: true,
            type: 'text'
          },
          {
            id: 'case_accessory',
            label: 'Protective case color, brand, or popsocket/stickers',
            placeholder: 'e.g. "Matte black Spigen case with clear ring stand"',
            required: false,
            type: 'text'
          },
          {
            id: 'lockscreen_wallpaper',
            label: 'Lockscreen wallpaper or unique screen condition *',
            placeholder: 'e.g. "Photo of sunset on mountains with cracked top right glass protector"',
            required: true,
            type: 'text'
          },
          qUniqueMark,
          qOtherSecret
        ]
      };
    }

    // Category 2: Keys
    if (cat.includes('key') || name.includes('key') || name.includes('fob')) {
      return {
        categoryLabel: 'Keys & Fobs',
        questions: [
          qLastSeen,
          {
            id: 'key_count',
            label: 'How many keys are on the ring/bunch? *',
            placeholder: 'e.g. "3 silver keys + 1 black plastic electronic door fob"',
            required: true,
            type: 'text'
          },
          {
            id: 'keychain_desc',
            label: 'Keychain, lanyard, or tag description *',
            placeholder: 'e.g. "Red woven Nike lanyard with a small bottle opener"',
            required: true,
            type: 'text'
          },
          {
            id: 'locks_unlocked',
            label: 'What does it unlock? (Vehicle brand, dorm, bike lock)',
            placeholder: 'e.g. "Honda car key with silver bike lock key"',
            required: false,
            type: 'text'
          },
          qUniqueMark,
          qOtherSecret
        ]
      };
    }

    // Category 3: Bags & Wallets
    if (cat.includes('bag') || cat.includes('wallet') || name.includes('wallet') || name.includes('backpack') || name.includes('purse')) {
      return {
        categoryLabel: 'Bag & Wallet Verification',
        questions: [
          qLastSeen,
          {
            id: 'brand_color',
            label: 'Brand, color, and exterior material *',
            placeholder: 'e.g. "Brown leather Tommy Hilfiger bi-fold wallet" or "Navy JanSport backpack"',
            required: true,
            type: 'text'
          },
          {
            id: 'contents_cards',
            label: 'Specific contents or cards inside *',
            placeholder: 'e.g. "Chase debit card ending in 4921, university meal pass, student ID in front slot"',
            required: true,
            type: 'textarea'
          },
          qAttachedInside,
          qUniqueMark,
          qOtherSecret
        ]
      };
    }

    // Category 4: IDs & Documents / Cards
    if (cat.includes('id') || cat.includes('card') || name.includes('card') || name.includes('license') || name.includes('passport')) {
      return {
        categoryLabel: 'ID & Card Verification',
        questions: [
          qLastSeen,
          {
            id: 'name_on_card',
            label: 'Exact full name printed on the card / document *',
            placeholder: 'e.g. "Vaishnavi Narkhede"',
            required: true,
            type: 'text'
          },
          {
            id: 'id_details',
            label: 'Department, roll number, or last 4 digits of ID *',
            placeholder: 'e.g. "Computer Science & Engineering, Roll #CS-2024-89"',
            required: true,
            type: 'text'
          },
          {
            id: 'holder_sleeve',
            label: 'Lanyard color or card holder sleeve',
            placeholder: 'e.g. "Clear plastic sleeve with blue university lanyard"',
            required: false,
            type: 'text'
          },
          qUniqueMark,
          qOtherSecret
        ]
      };
    }

    // Category 5: Fallback ("Other" / Universal Questions - Point 3 in image)
    return {
      categoryLabel: 'Universal Ownership Verification',
      questions: [
        qLastSeen,
        qUniqueMark,
        qAttachedInside,
        {
          id: 'use_context',
          label: 'Where and for what purpose did you last use this item? *',
          placeholder: 'e.g. "Used during Chemistry Lab experiment at Station 4 on Monday morning"',
          required: true,
          type: 'text'
        },
        qOtherSecret
      ]
    };
  }, [targetItem]);

  if (!isOpen || !targetItem) return null;

  const handleAnswerChange = (qId: string, val: string) => {
    setAnswers(prev => ({ ...prev, [qId]: val }));
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');

    // A person who reported the item as FOUND cannot claim it
    if (targetItem.type === 'FOUND' && targetItem.reporterEmail && currentUserEmail && 
        targetItem.reporterEmail.toLowerCase() === currentUserEmail.toLowerCase()) {
      setErrorMsg('You cannot claim an item that you reported finding.');
      return;
    }

    // Check that required questions are answered
    for (const q of questions) {
      if (q.required && (!answers[q.id] || !answers[q.id].trim())) {
        setErrorMsg(`Please answer the required question: "${q.label.replace(' *', '')}"`);
        return;
      }
    }

    // Format structured Q&A proof
    const formattedLines: string[] = [
      `[${categoryLabel} Verification Answers]`
    ];

    questions.forEach(q => {
      const ans = (answers[q.id] || '').trim();
      if (ans) {
        const cleanLabel = q.label.replace(' *', '');
        formattedLines.push(`• ${cleanLabel}: ${ans}`);
      }
    });

    const fullProof = formattedLines.join('\n');

    setIsSubmitting(true);

    try {
      await apiClient.submitClaim({
        itemId: targetItem.id,
        matchedItemId: linkedLostItemId,
        claimantEmail: currentUserEmail,
        claimantName: claimantName.trim(),
        contactPhone: claimantPhone.trim(),
        descriptionProof: fullProof,
      });

      setSuccessMsg('Your structured ownership verification has been submitted successfully! The finder / campus security can now verify your proof.');
      setTimeout(() => {
        setSuccessMsg('');
        onClaimSubmitted();
        onClose();
      }, 1600);
    } catch (err: any) {
      setErrorMsg(err.message || 'Failed to submit claim verification');
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div
        className="modal-content"
        onClick={(e) => e.stopPropagation()}
        style={{
          maxWidth: 620,
          backgroundColor: '#ffffff',
          maxHeight: '90vh',
          display: 'flex',
          flexDirection: 'column',
          padding: 0,
          overflow: 'hidden'
        }}
      >
        {/* Header */}
        <div style={{
          padding: '20px 24px',
          borderBottom: '1px solid var(--border-subtle)',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          backgroundColor: '#ffffff'
        }}>
          <div>
            <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              <div style={{
                width: 32,
                height: 32,
                borderRadius: 'var(--radius-sm)',
                backgroundColor: 'var(--primary-bg)',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                color: 'var(--primary)'
              }}>
                <ShieldCheck size={18} />
              </div>
              <h2 style={{ fontSize: '1.28rem', fontWeight: 800, margin: 0, color: 'var(--text-primary)' }}>
                Ownership Verification Questionnaire
              </h2>
            </div>
            <p style={{ fontSize: '0.84rem', color: 'var(--text-secondary)', margin: '4px 0 0 0' }}>
              Claiming found report: <strong>{targetItem.name}</strong> (#{targetItem.id})
            </p>
          </div>

          <button
            onClick={onClose}
            style={{
              background: 'var(--bg-surface)',
              border: 'none',
              borderRadius: 'var(--radius-full)',
              width: 32,
              height: 32,
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              color: 'var(--text-secondary)',
              cursor: 'pointer'
            }}
          >
            <X size={18} />
          </button>
        </div>

        {/* Scrollable Body */}
        <form onSubmit={handleSubmit} style={{ padding: '24px', overflowY: 'auto', flex: 1 }}>
          {isFounder && (
            <div style={{
              display: 'flex',
              alignItems: 'center',
              gap: 8,
              padding: '12px 16px',
              backgroundColor: 'rgba(239, 68, 68, 0.08)',
              color: '#b91c1c',
              border: '1px solid rgba(239, 68, 68, 0.25)',
              borderRadius: 'var(--radius-md)',
              fontSize: '0.86rem',
              fontWeight: 600,
              marginBottom: 16
            }}>
              <AlertCircle size={18} />
              <span>You reported finding this item. The founder who found an item cannot file an ownership claim on it.</span>
            </div>
          )}

          {errorMsg && (
            <div style={{
              display: 'flex',
              alignItems: 'center',
              gap: 8,
              padding: '10px 14px',
              backgroundColor: 'var(--lost-bg)',
              color: 'var(--lost-color)',
              borderRadius: 'var(--radius-md)',
              fontSize: '0.86rem',
              marginBottom: 16
            }}>
              <AlertCircle size={16} />
              <span>{errorMsg}</span>
            </div>
          )}

          {successMsg && (
            <div style={{
              display: 'flex',
              alignItems: 'center',
              gap: 8,
              padding: '10px 14px',
              backgroundColor: 'var(--found-bg)',
              color: 'var(--found-color)',
              borderRadius: 'var(--radius-md)',
              fontSize: '0.86rem',
              marginBottom: 16
            }}>
              <CheckCircle2 size={16} />
              <span>{successMsg}</span>
            </div>
          )}

          {/* Context Banner */}
          <div style={{
            padding: '12px 16px',
            backgroundColor: targetItem.verificationMode === 'PHYSICAL_INSPECTION' ? 'rgba(5, 150, 105, 0.08)' : 'rgba(79, 70, 229, 0.06)',
            borderRadius: 'var(--radius-md)',
            border: targetItem.verificationMode === 'PHYSICAL_INSPECTION' ? '1px solid rgba(5, 150, 105, 0.25)' : '1px solid rgba(79, 70, 229, 0.2)',
            marginBottom: 20,
            display: 'flex',
            alignItems: 'flex-start',
            gap: 10
          }}>
            {targetItem.verificationMode === 'PHYSICAL_INSPECTION' ? (
              <>
                <UserCheck size={18} color="#059669" style={{ flexShrink: 0, marginTop: 2 }} />
                <div>
                  <div style={{ fontSize: '0.85rem', fontWeight: 700, color: '#065f46', marginBottom: 2 }}>
                    Physical In-Person Verification Handover ({categoryLabel})
                  </div>
                  <div style={{ fontSize: '0.82rem', color: '#047857', lineHeight: 1.4 }}>
                    This item has been designated by the founder for in-person physical inspection at handover or the campus security desk. Please answer the location and identifying questions below to confirm context.
                  </div>
                </div>
              </>
            ) : (
              <>
                <Lock size={18} color="var(--primary)" style={{ flexShrink: 0, marginTop: 2 }} />
                <div>
                  <div style={{ fontSize: '0.85rem', fontWeight: 700, color: 'var(--primary)', marginBottom: 2 }}>
                    Secret Challenge Ownership Verification ({categoryLabel})
                  </div>
                  <div style={{ fontSize: '0.82rem', color: 'var(--text-secondary)', lineHeight: 1.4 }}>
                    The founder has configured private challenge answers. Please answer the category questions below as accurately as possible. Our DAA algorithm will match your answers with the founder's secret record.
                  </div>
                </div>
              </>
            )}
          </div>

          {/* Claimant Details */}
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 14, marginBottom: 18 }}>
            <div>
              <label className="form-label" style={{ fontWeight: 600, fontSize: '0.84rem' }}>Claimant Full Name *</label>
              <input
                type="text"
                required
                value={claimantName}
                onChange={(e) => setClaimantName(e.target.value)}
                className="form-input"
              />
            </div>
            <div>
              <label className="form-label" style={{ fontWeight: 600, fontSize: '0.84rem' }}>Contact Phone *</label>
              <input
                type="text"
                required
                value={claimantPhone}
                onChange={(e) => setClaimantPhone(e.target.value)}
                className="form-input"
              />
            </div>
          </div>

          {/* Link to previous lost report */}
          {userLostReports.length > 0 && (
            <div style={{ marginBottom: 20 }}>
              <label className="form-label" style={{ fontWeight: 600, fontSize: '0.84rem' }}>
                Link to Prior Lost Report (Optional)
              </label>
              <select
                value={linkedLostItemId || ''}
                onChange={(e) => setLinkedLostItemId(e.target.value ? Number(e.target.value) : undefined)}
                className="form-input"
              >
                <option value="">No linked report (Standalone claim)</option>
                {userLostReports.map(r => (
                  <option key={r.id} value={r.id}>
                    #{r.id} - {r.name} ({r.date} at {r.location})
                  </option>
                ))}
              </select>
            </div>
          )}

          {/* Dynamic Ownership Questionnaire */}
          <div style={{
            padding: '16px',
            backgroundColor: 'var(--bg-surface)',
            borderRadius: 'var(--radius-md)',
            border: '1px solid var(--border-subtle)',
            marginBottom: 20
          }}>
            <h3 style={{
              fontSize: '0.94rem',
              fontWeight: 800,
              color: 'var(--text-primary)',
              margin: '0 0 14px',
              display: 'flex',
              alignItems: 'center',
              gap: 6
            }}>
              <HelpCircle size={15} color="var(--primary)" /> Specific Ownership Questions:
            </h3>

            <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
              {questions.map((q, idx) => (
                <div key={q.id}>
                  <label className="form-label" style={{ fontSize: '0.84rem', fontWeight: 600, marginBottom: 4 }}>
                    {idx + 1}. {q.label}
                  </label>
                  {q.type === 'textarea' ? (
                    <textarea
                      rows={2}
                      required={q.required}
                      value={answers[q.id] || ''}
                      onChange={(e) => handleAnswerChange(q.id, e.target.value)}
                      placeholder={q.placeholder}
                      className="form-input"
                      style={{ resize: 'vertical' }}
                    />
                  ) : (
                    <input
                      type="text"
                      required={q.required}
                      value={answers[q.id] || ''}
                      onChange={(e) => handleAnswerChange(q.id, e.target.value)}
                      placeholder={q.placeholder}
                      className="form-input"
                    />
                  )}
                </div>
              ))}
            </div>
          </div>

          {/* Footer Actions */}
          <div style={{
            display: 'flex',
            justifyContent: 'flex-end',
            gap: 10,
            paddingTop: 16,
            borderTop: '1px solid var(--border-subtle)'
          }}>
            <button
              type="button"
              onClick={onClose}
              disabled={isSubmitting}
              className="btn-secondary"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={isSubmitting || isFounder}
              className="btn-primary"
            >
              {isSubmitting ? 'Submitting Verification...' : isFounder ? 'Cannot Claim Own Found Item' : 'Submit Claim & Answers'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
