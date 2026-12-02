import React, { useState, useEffect, useRef, useMemo } from 'react';
import { Search, PlusCircle, X, History, Sparkles, ArrowRight } from 'lucide-react';
import { apiClient } from '../api/client';
import type { Item } from '../types';

interface HeroSectionProps {
  searchQuery: string;
  setSearchQuery: (q: string) => void;
  onSearchSubmit: (q: string) => void;
  onSelectSuggestion: (s: string) => void;
  onOpenReportModal: (type: 'LOST' | 'FOUND') => void;
  totalItemsCount: number;
  existingItems?: Item[];
  onInspectItem?: (item: Item) => void;
}

const SEARCH_HISTORY_KEY = 'campus_lost_found_search_history';

function getSearchHistory(): string[] {
  try {
    const raw = localStorage.getItem(SEARCH_HISTORY_KEY);
    return raw ? JSON.parse(raw) : [];
  } catch {
    return [];
  }
}

function saveSearchHistoryItem(term: string) {
  const clean = term.trim();
  if (!clean) return;
  try {
    const history = getSearchHistory().filter((t) => t.toLowerCase() !== clean.toLowerCase());
    history.unshift(clean);
    localStorage.setItem(SEARCH_HISTORY_KEY, JSON.stringify(history.slice(0, 6)));
  } catch {
    // ignore
  }
}

function removeSearchHistoryItem(term: string) {
  try {
    const history = getSearchHistory().filter((t) => t.toLowerCase() !== term.toLowerCase());
    localStorage.setItem(SEARCH_HISTORY_KEY, JSON.stringify(history));
  } catch {
    // ignore
  }
}

function clearAllSearchHistory() {
  try {
    localStorage.removeItem(SEARCH_HISTORY_KEY);
  } catch {
    // ignore
  }
}

export const HeroSection: React.FC<HeroSectionProps> = ({
  searchQuery,
  setSearchQuery,
  onSearchSubmit,
  onSelectSuggestion,
  onOpenReportModal,
  totalItemsCount: _totalItemsCount,
  existingItems = [],
  onInspectItem
}) => {
  const [keywordSuggestions, setKeywordSuggestions] = useState<string[]>([]);
  const [searchHistory, setSearchHistory] = useState<string[]>([]);
  const [isOpen, setIsOpen] = useState(false);
  const dropdownRef = useRef<HTMLDivElement>(null);

  // Load search history on mount
  useEffect(() => {
    setSearchHistory(getSearchHistory());
  }, []);

  // Fetch Trie keyword suggestions safely
  useEffect(() => {
    if (searchQuery.trim().length >= 2) {
      apiClient.getSuggestions(searchQuery)
        .then((res) => {
          setKeywordSuggestions(Array.isArray(res) ? res : []);
        })
        .catch((err) => {
          console.warn('Failed to load suggestions:', err);
          setKeywordSuggestions([]);
        });
    } else {
      setKeywordSuggestions([]);
    }
  }, [searchQuery]);

  // Click outside listener
  useEffect(() => {
    const handleClickOutside = (e: MouseEvent) => {
      if (dropdownRef.current && !dropdownRef.current.contains(e.target as Node)) {
        setIsOpen(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  // Filter existing reported items matching the search query
  const matchingReportedItems = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!q || !existingItems || existingItems.length === 0) return [];

    return existingItems
      .filter((item) => {
        const nameMatch = item.name?.toLowerCase().includes(q);
        const descMatch = item.description?.toLowerCase().includes(q);
        const locMatch = item.location?.toLowerCase().includes(q);
        const catMatch = item.category?.toLowerCase().includes(q);
        return nameMatch || descMatch || locMatch || catMatch;
      })
      .slice(0, 5);
  }, [existingItems, searchQuery]);

  // Recently reported items (top 4 latest items in database)
  const recentlyReportedItems = useMemo(() => {
    if (!existingItems || existingItems.length === 0) return [];
    return existingItems.slice(0, 4);
  }, [existingItems]);

  const handleExecuteSearch = (termToSearch: string) => {
    const clean = termToSearch.trim();
    if (clean) {
      saveSearchHistoryItem(clean);
      setSearchHistory(getSearchHistory());
    }
    setSearchQuery(clean);
    onSearchSubmit(clean);
    setIsOpen(false);
  };

  const handleClearHistoryItem = (e: React.MouseEvent, term: string) => {
    e.stopPropagation();
    removeSearchHistoryItem(term);
    setSearchHistory(getSearchHistory());
  };

  const handleClearAllHistory = (e: React.MouseEvent) => {
    e.stopPropagation();
    clearAllSearchHistory();
    setSearchHistory([]);
  };

  const hasDropdownContent =
    searchQuery.trim().length > 0
      ? matchingReportedItems.length > 0 || keywordSuggestions.length > 0 || searchQuery.trim().length >= 2
      : searchHistory.length > 0 || recentlyReportedItems.length > 0;

  return (
    <div className="hero-container" style={{
      padding: '40px 20px 20px',
      maxWidth: 1280,
      margin: '0 auto',
      textAlign: 'center'
    }}>
      {/* Main Headline */}
      <h1 className="hero-headline" style={{
        margin: '0 auto 24px',
        lineHeight: 1.15
      }}>
        <span style={{
          display: 'block',
          fontFamily: "'Plus Jakarta Sans', 'Inter', -apple-system, BlinkMacSystemFont, sans-serif",
          fontSize: 'clamp(1.85rem, 6.4vw, 3.8rem)',
          fontWeight: 800,
          color: '#0f172a',
          letterSpacing: '-0.035em',
          lineHeight: 1.16
        }}>
          Lost something?
        </span>
        <span style={{
          display: 'inline-block',
          fontFamily: "'Plus Jakarta Sans', 'Inter', -apple-system, BlinkMacSystemFont, sans-serif",
          fontSize: 'clamp(1.85rem, 6.4vw, 3.8rem)',
          fontWeight: 800,
          letterSpacing: '-0.03em',
          background: 'linear-gradient(135deg, #1d4ed8 0%, #0284c7 35%, #059669 70%, #7c3aed 100%)',
          WebkitBackgroundClip: 'text',
          WebkitTextFillColor: 'transparent',
          marginTop: 6,
          lineHeight: 1.18
        }}>
          Let’s bring it back to you.
        </span>
      </h1>

      {/* Prominent Search Bar with Dynamic Focus Glow */}
      <div
        ref={dropdownRef}
        className="hero-search-wrapper"
        style={{
          position: 'relative',
          maxWidth: 720,
          margin: '0 auto 24px'
        }}
      >
        <div style={{
          position: 'relative',
          display: 'flex',
          alignItems: 'center',
          backgroundColor: '#ffffff',
          border: '1.5px solid var(--border-medium)',
          borderRadius: 'var(--radius-lg)',
          boxShadow: 'var(--shadow-md)',
          transition: 'all 0.25s ease'
        }}>
          {/* Search Icon (Clickable) */}
          <button
            type="button"
            onClick={() => handleExecuteSearch(searchQuery)}
            style={{
              position: 'absolute',
              left: 14,
              background: 'none',
              border: 'none',
              padding: 0,
              cursor: 'pointer',
              color: 'var(--primary)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center'
            }}
            aria-label="Submit search"
          >
            <Search size={20} />
          </button>

          <input
            type="text"
            value={searchQuery}
            onFocus={() => setIsOpen(true)}
            onChange={(e) => {
              setSearchQuery(e.target.value);
              setIsOpen(true);
            }}
            onKeyDown={(e) => {
              if (e.key === 'Enter') {
                e.preventDefault();
                handleExecuteSearch(searchQuery);
              }
            }}
            placeholder="Search lost items, found listings, or location..."
            className="hero-search-input"
            style={{
              width: '100%',
              padding: '16px 140px 16px 48px',
              backgroundColor: 'transparent',
              border: 'none',
              outline: 'none',
              fontSize: '1.02rem',
              fontWeight: 500,
              color: 'var(--text-primary)',
              borderRadius: 'var(--radius-lg)'
            }}
          />

          {/* Right Controls: Clear button + Search Button */}
          <div style={{
            position: 'absolute',
            right: 8,
            display: 'flex',
            alignItems: 'center',
            gap: 6
          }}>
            {searchQuery && (
              <button
                type="button"
                onClick={() => {
                  setSearchQuery('');
                  onSearchSubmit('');
                }}
                style={{
                  background: 'var(--bg-surface)',
                  border: 'none',
                  borderRadius: '50%',
                  width: 28,
                  height: 28,
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  color: 'var(--text-muted)',
                  cursor: 'pointer'
                }}
                aria-label="Clear search input"
              >
                <X size={15} />
              </button>
            )}

            <button
              type="button"
              onClick={() => handleExecuteSearch(searchQuery)}
              className="btn-primary"
              style={{
                padding: '8px 18px',
                fontSize: '0.86rem',
                fontWeight: 700,
                borderRadius: 'var(--radius-md)',
                display: 'flex',
                alignItems: 'center',
                gap: 6,
                boxShadow: 'none'
              }}
            >
              <Search size={15} /> Search
            </button>
          </div>
        </div>

        {/* Dynamic Suggestions & History Dropdown */}
        {isOpen && hasDropdownContent && (
          <div style={{
            position: 'absolute',
            top: 'calc(100% + 8px)',
            left: 0,
            right: 0,
            backgroundColor: '#ffffff',
            border: '1.5px solid var(--border-subtle)',
            borderRadius: 'var(--radius-lg)',
            boxShadow: 'var(--shadow-xl)',
            zIndex: 60,
            textAlign: 'left',
            overflow: 'hidden',
            maxHeight: 460,
            overflowY: 'auto',
            animation: 'slideUp 0.18s ease-out'
          }}>
            {/* Case A: User has typed a query */}
            {searchQuery.trim().length > 0 ? (
              <>
                {/* 1. Direct Matching Reported Items */}
                {matchingReportedItems.length > 0 && (
                  <div>
                    <div style={{
                      padding: '10px 16px',
                      fontSize: '0.74rem',
                      color: 'var(--text-muted)',
                      textTransform: 'uppercase',
                      fontWeight: 800,
                      letterSpacing: '0.06em',
                      backgroundColor: 'var(--bg-surface)',
                      borderBottom: '1px solid var(--border-subtle)',
                      display: 'flex',
                      alignItems: 'center',
                      gap: 6
                    }}>
                      <Sparkles size={13} color="var(--primary)" /> Matching Reported Items
                    </div>
                    {matchingReportedItems.map((item) => (
                      <div
                        key={item.id}
                        onClick={() => {
                          handleExecuteSearch(item.name);
                          if (onInspectItem) {
                            onInspectItem(item);
                          }
                        }}
                        style={{
                          padding: '12px 16px',
                          display: 'flex',
                          alignItems: 'center',
                          justifyContent: 'space-between',
                          gap: 12,
                          cursor: 'pointer',
                          borderBottom: '1px solid var(--border-subtle)',
                          transition: 'background-color 0.15s ease'
                        }}
                        onMouseEnter={(e) => (e.currentTarget.style.backgroundColor = 'var(--bg-surface)')}
                        onMouseLeave={(e) => (e.currentTarget.style.backgroundColor = 'transparent')}
                      >
                        <div style={{ display: 'flex', alignItems: 'center', gap: 12, minWidth: 0 }}>
                          <span className={`badge ${item.type === 'LOST' ? 'badge-lost' : 'badge-found'}`} style={{ fontSize: '0.72rem', padding: '2px 8px' }}>
                            {item.type}
                          </span>
                          <div style={{ minWidth: 0 }}>
                            <div style={{ fontWeight: 700, fontSize: '0.92rem', color: 'var(--text-primary)', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                              {item.name}
                            </div>
                            <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)', display: 'flex', alignItems: 'center', gap: 10 }}>
                              <span>📍 {item.location}</span>
                              <span>📅 {item.date}</span>
                            </div>
                          </div>
                        </div>

                        <span style={{ fontSize: '0.75rem', color: 'var(--primary)', fontWeight: 600, display: 'flex', alignItems: 'center', gap: 4, flexShrink: 0 }}>
                          View Item <ArrowRight size={13} />
                        </span>
                      </div>
                    ))}
                  </div>
                )}

                {/* 2. Keyword Autocomplete from Trie */}
                {keywordSuggestions.length > 0 && (
                  <div>
                    <div style={{
                      padding: '10px 16px',
                      fontSize: '0.74rem',
                      color: 'var(--text-muted)',
                      textTransform: 'uppercase',
                      fontWeight: 800,
                      letterSpacing: '0.06em',
                      backgroundColor: 'var(--bg-surface)',
                      borderBottom: '1px solid var(--border-subtle)',
                      borderTop: matchingReportedItems.length > 0 ? '1px solid var(--border-subtle)' : 'none'
                    }}>
                      Related Keywords (Trie Prefix Search)
                    </div>
                    {keywordSuggestions.map((kw, idx) => (
                      <div
                        key={idx}
                        onClick={() => {
                          handleExecuteSearch(kw);
                          onSelectSuggestion(kw);
                        }}
                        style={{
                          padding: '11px 18px',
                          fontSize: '0.9rem',
                          color: 'var(--text-primary)',
                          cursor: 'pointer',
                          display: 'flex',
                          alignItems: 'center',
                          gap: 10,
                          borderBottom: idx < keywordSuggestions.length - 1 ? '1px solid var(--border-subtle)' : 'none',
                          transition: 'background-color 0.12s ease'
                        }}
                        onMouseEnter={(e) => (e.currentTarget.style.backgroundColor = 'var(--bg-surface)')}
                        onMouseLeave={(e) => (e.currentTarget.style.backgroundColor = 'transparent')}
                      >
                        <Search size={15} color="var(--primary)" />
                        <span style={{ fontWeight: 600 }}>{kw}</span>
                      </div>
                    ))}
                  </div>
                )}

                {/* No matching items preview */}
                {matchingReportedItems.length === 0 && keywordSuggestions.length === 0 && (
                  <div
                    onClick={() => handleExecuteSearch(searchQuery)}
                    style={{
                      padding: '16px 20px',
                      fontSize: '0.9rem',
                      color: 'var(--text-secondary)',
                      cursor: 'pointer',
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'space-between'
                    }}
                    onMouseEnter={(e) => (e.currentTarget.style.backgroundColor = 'var(--bg-surface)')}
                    onMouseLeave={(e) => (e.currentTarget.style.backgroundColor = 'transparent')}
                  >
                    <span>Search all reports for: <strong>"{searchQuery}"</strong></span>
                    <span className="btn-secondary" style={{ padding: '4px 10px', fontSize: '0.78rem' }}>
                      Press Enter ↵
                    </span>
                  </div>
                )}
              </>
            ) : (
              /* Case B: Search input is empty (Recent Searches & Recently Reported Items) */
              <>
                {/* 1. Search History */}
                {searchHistory.length > 0 && (
                  <div style={{ borderBottom: '1px solid var(--border-subtle)' }}>
                    <div style={{
                      padding: '10px 16px',
                      fontSize: '0.74rem',
                      color: 'var(--text-muted)',
                      textTransform: 'uppercase',
                      fontWeight: 800,
                      letterSpacing: '0.06em',
                      backgroundColor: 'var(--bg-surface)',
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'space-between'
                    }}>
                      <span style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                        <History size={13} color="var(--primary)" /> Recent Searches
                      </span>
                      <button
                        type="button"
                        onClick={handleClearAllHistory}
                        style={{
                          background: 'none',
                          border: 'none',
                          fontSize: '0.72rem',
                          color: 'var(--text-muted)',
                          cursor: 'pointer',
                          padding: 0
                        }}
                      >
                        Clear History
                      </button>
                    </div>

                    <div style={{ padding: '10px 14px', display: 'flex', flexWrap: 'wrap', gap: 8 }}>
                      {searchHistory.map((term, idx) => (
                        <div
                          key={idx}
                          onClick={() => handleExecuteSearch(term)}
                          style={{
                            padding: '6px 12px',
                            backgroundColor: 'var(--bg-surface)',
                            border: '1px solid var(--border-medium)',
                            borderRadius: 'var(--radius-full)',
                            fontSize: '0.84rem',
                            fontWeight: 600,
                            color: 'var(--text-primary)',
                            display: 'flex',
                            alignItems: 'center',
                            gap: 8,
                            cursor: 'pointer',
                            transition: 'all 0.15s ease'
                          }}
                          onMouseEnter={(e) => (e.currentTarget.style.borderColor = 'var(--primary)')}
                          onMouseLeave={(e) => (e.currentTarget.style.borderColor = 'var(--border-medium)')}
                        >
                          <History size={12} color="var(--text-muted)" />
                          <span>{term}</span>
                          <span
                            onClick={(e) => handleClearHistoryItem(e, term)}
                            style={{
                              marginLeft: 2,
                              color: 'var(--text-muted)',
                              fontSize: '0.8rem',
                              cursor: 'pointer',
                              display: 'flex',
                              alignItems: 'center'
                            }}
                          >
                            ×
                          </span>
                        </div>
                      ))}
                    </div>
                  </div>
                )}

                {/* 2. Recently Reported Items Preview */}
                {recentlyReportedItems.length > 0 && (
                  <div>
                    <div style={{
                      padding: '10px 16px',
                      fontSize: '0.74rem',
                      color: 'var(--text-muted)',
                      textTransform: 'uppercase',
                      fontWeight: 800,
                      letterSpacing: '0.06em',
                      backgroundColor: 'var(--bg-surface)',
                      borderBottom: '1px solid var(--border-subtle)',
                      display: 'flex',
                      alignItems: 'center',
                      gap: 6
                    }}>
                      <Sparkles size={13} color="var(--primary)" /> Existing Reported Items On Campus
                    </div>
                    {recentlyReportedItems.map((item) => (
                      <div
                        key={item.id}
                        onClick={() => {
                          handleExecuteSearch(item.name);
                          if (onInspectItem) {
                            onInspectItem(item);
                          }
                        }}
                        style={{
                          padding: '12px 16px',
                          display: 'flex',
                          alignItems: 'center',
                          justifyContent: 'space-between',
                          gap: 12,
                          cursor: 'pointer',
                          borderBottom: '1px solid var(--border-subtle)',
                          transition: 'background-color 0.15s ease'
                        }}
                        onMouseEnter={(e) => (e.currentTarget.style.backgroundColor = 'var(--bg-surface)')}
                        onMouseLeave={(e) => (e.currentTarget.style.backgroundColor = 'transparent')}
                      >
                        <div style={{ display: 'flex', alignItems: 'center', gap: 12, minWidth: 0 }}>
                          <span className={`badge ${item.type === 'LOST' ? 'badge-lost' : 'badge-found'}`} style={{ fontSize: '0.72rem', padding: '2px 8px' }}>
                            {item.type}
                          </span>
                          <div style={{ minWidth: 0 }}>
                            <div style={{ fontWeight: 700, fontSize: '0.92rem', color: 'var(--text-primary)', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                              {item.name}
                            </div>
                            <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)', display: 'flex', alignItems: 'center', gap: 10 }}>
                              <span>📍 {item.location}</span>
                              <span className="badge-category" style={{ fontSize: '0.7rem', padding: '1px 6px' }}>{item.category}</span>
                            </div>
                          </div>
                        </div>

                        <span style={{ fontSize: '0.75rem', color: 'var(--primary)', fontWeight: 600, display: 'flex', alignItems: 'center', gap: 4, flexShrink: 0 }}>
                          View Item <ArrowRight size={13} />
                        </span>
                      </div>
                    ))}
                  </div>
                )}
              </>
            )}
          </div>
        )}
      </div>

      {/* Main Actions with Elevated Gradients */}
      <div className="hero-actions" style={{ display: 'flex', justifyContent: 'center', alignItems: 'center', gap: 14, flexWrap: 'wrap', marginBottom: 36 }}>
        <button
          onClick={() => onOpenReportModal('LOST')}
          className="btn-destructive"
          style={{ padding: '14px 28px', fontSize: '0.98rem' }}
        >
          <PlusCircle size={20} /> Report a Lost Item
        </button>

        <button
          onClick={() => onOpenReportModal('FOUND')}
          className="btn-primary"
          style={{
            padding: '14px 28px',
            fontSize: '0.98rem',
            background: 'linear-gradient(135deg, #059669 0%, #10b981 100%)',
            boxShadow: '0 4px 14px rgba(5, 150, 105, 0.3)'
          }}
        >
          <PlusCircle size={20} /> Report a Found Item
        </button>
      </div>
    </div>
  );
};
