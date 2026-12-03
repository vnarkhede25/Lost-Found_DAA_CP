import type {
  Item, Match, Claim, Notification, AuditLog, AdminOverview,
  DAASearchBenchmark, DAAMergeSortResult, DAALcsResult, DAABipartiteResult, DAAGreedyResult
} from '../types';

const API_BASE = '/api';

function getAuthToken(): string | null {
  try {
    const raw = localStorage.getItem('lostfound_auth');
    if (raw) {
      const parsed = JSON.parse(raw);
      return parsed?.token || null;
    }
  } catch {
    // ignore corrupted localStorage
  }
  return null;
}

function buildHeaders(extra?: Record<string, string>): Record<string, string> {
  const headers: Record<string, string> = { ...(extra || {}) };
  const token = getAuthToken();
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }
  return headers;
}

async function parseJsonResponse(res: Response): Promise<any> {
  const text = await res.text();
  try {
    return JSON.parse(text);
  } catch {
    return { error: text || `HTTP ${res.status}: ${res.statusText}` };
  }
}

export const apiClient = {
  // Authentication API
  async login(email: string, password: string): Promise<{ success: boolean; token?: string; user?: any; error?: string }> {
    try {
      const res = await fetch(`${API_BASE}/auth/login`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email, password }),
      });
      const data = await parseJsonResponse(res);
      if (!res.ok) {
        return { success: false, error: data.error || 'Invalid credentials' };
      }
      return data;
    } catch (err: any) {
      return { success: false, error: err.message || 'Network error connecting to authentication server' };
    }
  },

  async register(username: string, email: string, password: string): Promise<{ success: boolean; token?: string; user?: any; error?: string }> {
    try {
      const res = await fetch(`${API_BASE}/auth/register`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, email, password }),
      });
      const data = await parseJsonResponse(res);
      if (!res.ok) {
        return { success: false, error: data.error || 'Registration failed' };
      }
      return data;
    } catch (err: any) {
      return { success: false, error: err.message || 'Network error connecting to registration server' };
    }
  },

  // Items API
  async getItems(params?: { type?: string; category?: string; status?: string; q?: string; sortBy?: string; viewerEmail?: string }): Promise<Item[]> {
    const searchParams = new URLSearchParams();
    if (params?.type && params.type !== 'ALL') searchParams.append('type', params.type);
    if (params?.category && params.category !== 'ALL') searchParams.append('category', params.category);
    if (params?.status && params.status !== 'ALL') searchParams.append('status', params.status);
    if (params?.q) searchParams.append('q', params.q);
    if (params?.sortBy) searchParams.append('sortBy', params.sortBy);
    if (params?.viewerEmail) searchParams.append('viewerEmail', params.viewerEmail);

    try {
      const res = await fetch(`${API_BASE}/items?${searchParams.toString()}`, {
        headers: buildHeaders(),
      });
      if (res.ok) {
        const data = await parseJsonResponse(res);
        if (Array.isArray(data)) return data;
      }
    } catch (err) {
      console.warn('Backend fetch failed, returning empty items array:', err);
    }
    return [];
  },

  // Autocomplete suggestions via Trie and Search APIs
  async getSuggestions(q: string): Promise<string[]> {
    if (!q || !q.trim()) return [];
    try {
      const res = await fetch(`${API_BASE}/search/suggestions?q=${encodeURIComponent(q.trim())}`, {
        headers: buildHeaders(),
      });
      if (res.ok) {
        const data = await parseJsonResponse(res);
        if (Array.isArray(data)) return data;
      }
    } catch (err) {
      console.warn('Failed to fetch search suggestions:', err);
    }
    return [];
  },

  async createItem(item: Partial<Item>): Promise<Item> {
    const res = await fetch(`${API_BASE}/items`, {
      method: 'POST',
      headers: buildHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify(item),
    });
    if (!res.ok) {
      const err = await parseJsonResponse(res);
      throw new Error(err.error || 'Failed to create item');
    }
    return await res.json();
  },

  async withdrawItem(id: number, actorEmail: string): Promise<boolean> {
    const res = await fetch(`${API_BASE}/items/${id}/withdraw?actorEmail=${encodeURIComponent(actorEmail)}`, {
      method: 'POST',
      headers: buildHeaders(),
    });
    if (!res.ok) {
      const err = await parseJsonResponse(res);
      throw new Error(err.error || 'Failed to withdraw item');
    }
    return true;
  },

  async deleteItem(id: number): Promise<boolean> {
    const res = await fetch(`${API_BASE}/items/${id}`, {
      method: 'DELETE',
      headers: buildHeaders(),
    });
    return res.ok;
  },

  // Matches API
  async getMatches(viewerEmail?: string): Promise<Match[]> {
    try {
      const url = viewerEmail ? `${API_BASE}/matches?viewerEmail=${encodeURIComponent(viewerEmail)}` : `${API_BASE}/matches`;
      const res = await fetch(url, {
        headers: buildHeaders(),
      });
      if (res.ok) return await res.json();
    } catch (err) {
      console.warn('Backend matches fetch failed:', err);
    }
    return [];
  },

  // Ownership Claims API
  async submitClaim(claim: {
    itemId: number;
    matchedItemId?: number;
    claimantEmail: string;
    claimantName: string;
    contactPhone?: string;
    descriptionProof: string;
    proofPhotoUrl?: string;
  }): Promise<Claim> {
    const res = await fetch(`${API_BASE}/claims`, {
      method: 'POST',
      headers: buildHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify(claim),
    });
    if (!res.ok) {
      const err = await parseJsonResponse(res);
      throw new Error(err.error || 'Failed to submit ownership claim');
    }
    return await res.json();
  },

  async getMyClaims(email: string): Promise<Claim[]> {
    if (!getAuthToken()) return [];
    try {
      const res = await fetch(`${API_BASE}/claims/my?email=${encodeURIComponent(email)}`, {
        headers: buildHeaders(),
      });
      if (res.ok) return await res.json();
    } catch (err) {
      console.warn('Failed to fetch user claims:', err);
    }
    return [];
  },

  async getAllClaims(status?: string, viewerEmail?: string): Promise<Claim[]> {
    if (!getAuthToken()) return [];
    try {
      const params = new URLSearchParams();
      if (status && status !== 'ALL') params.append('status', status);
      if (viewerEmail) params.append('viewerEmail', viewerEmail);
      const qs = params.toString();
      const url = qs ? `${API_BASE}/claims?${qs}` : `${API_BASE}/claims`;
      const res = await fetch(url, {
        headers: buildHeaders(),
      });
      if (res.ok) return await res.json();
    } catch (err) {
      console.warn('Failed to fetch all claims:', err);
    }
    return [];
  },

  async reviewClaim(id: number, decision: 'APPROVED' | 'REJECTED', adminNotes: string, adminEmail: string): Promise<Claim> {
    const res = await fetch(`${API_BASE}/claims/${id}/review`, {
      method: 'POST',
      headers: buildHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify({ decision, adminNotes, adminEmail }),
    });
    if (!res.ok) {
      const err = await parseJsonResponse(res);
      throw new Error(err.error || 'Failed to review claim');
    }
    return await res.json();
  },

  async confirmHandover(id: number, handoverNotes: string, adminEmail: string): Promise<Claim> {
    const res = await fetch(`${API_BASE}/claims/${id}/handover`, {
      method: 'POST',
      headers: buildHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify({ handoverNotes, adminEmail }),
    });
    if (!res.ok) {
      const err = await parseJsonResponse(res);
      throw new Error(err.error || 'Failed to confirm physical handover');
    }
    return await res.json();
  },

  async verifyAndShareClaim(
    id: number,
    finderEmail: string,
    isCorrect: boolean,
    sharePhone: boolean,
    shareEmail: boolean,
    notes?: string
  ): Promise<Claim> {
    const res = await fetch(`${API_BASE}/claims/${id}/verify-and-share`, {
      method: 'POST',
      headers: buildHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify({ finderEmail, isCorrect, sharePhone, shareEmail, notes }),
    });
    if (!res.ok) {
      const err = await parseJsonResponse(res);
      throw new Error(err.error || 'Failed to verify claim');
    }
    return await res.json();
  },

  async claimantShareContact(
    id: number,
    claimantEmail: string,
    shareContact: boolean,
    sharePhone: boolean,
    shareEmail: boolean
  ): Promise<Claim> {
    const res = await fetch(`${API_BASE}/claims/${id}/claimant-share-contact`, {
      method: 'POST',
      headers: buildHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify({ claimantEmail, shareContact, sharePhone, shareEmail }),
    });
    if (!res.ok) {
      const err = await parseJsonResponse(res);
      throw new Error(err.error || 'Failed to submit contact sharing preferences');
    }
    return await res.json();
  },

  async confirmReceived(id: number, ownerEmail: string): Promise<Claim> {
    const res = await fetch(`${API_BASE}/claims/${id}/confirm-received`, {
      method: 'POST',
      headers: buildHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify({ ownerEmail }),
    });
    if (!res.ok) {
      const err = await parseJsonResponse(res);
      throw new Error(err.error || 'Failed to confirm received');
    }
    return await res.json();
  },

  // Notifications API
  async getNotifications(email: string): Promise<Notification[]> {
    if (!email || !getAuthToken()) return [];
    try {
      const res = await fetch(`${API_BASE}/notifications?email=${encodeURIComponent(email)}`, {
        headers: buildHeaders(),
      });
      if (res.ok) return await res.json();
    } catch (err) {
      console.warn('Failed to fetch notifications:', err);
    }
    return [];
  },

  async markNotificationRead(id: number): Promise<boolean> {
    if (!getAuthToken()) return false;
    try {
      const res = await fetch(`${API_BASE}/notifications/${id}/read`, {
        method: 'POST',
        headers: buildHeaders(),
      });
      return res.ok;
    } catch {
      return false;
    }
  },

  async markAllNotificationsRead(email: string): Promise<boolean> {
    if (!getAuthToken()) return false;
    try {
      const res = await fetch(`${API_BASE}/notifications/read-all?email=${encodeURIComponent(email)}`, {
        method: 'POST',
        headers: buildHeaders(),
      });
      return res.ok;
    } catch {
      return false;
    }
  },

  async clearNotifications(email: string): Promise<boolean> {
    if (!getAuthToken()) return false;
    try {
      const res = await fetch(`${API_BASE}/notifications?email=${encodeURIComponent(email)}`, {
        method: 'DELETE',
        headers: buildHeaders(),
      });
      return res.ok;
    } catch {
      return false;
    }
  },

  // Admin Overview & Audit Logs
  async getAdminOverview(): Promise<AdminOverview> {
    try {
      const res = await fetch(`${API_BASE}/admin/overview`, {
        headers: buildHeaders(),
      });
      if (res.ok) return await res.json();
    } catch (err) {
      console.warn('Failed to fetch admin overview:', err);
    }
    return {
      openLostCount: 0,
      openFoundCount: 0,
      claimPendingItemsCount: 0,
      returnedItemsCount: 0,
      pendingClaimsCount: 0,
      totalReports: 0,
      auditLogsCount: 0,
    };
  },

  async getAuditLogs(): Promise<AuditLog[]> {
    try {
      const res = await fetch(`${API_BASE}/admin/audit-logs`, {
        headers: buildHeaders(),
      });
      if (res.ok) return await res.json();
    } catch (err) {
      console.warn('Failed to fetch audit logs:', err);
    }
    return [];
  },

  // DAA Real Algorithm Benchmarks
  async getDAASearchBenchmark(q: string = 'library'): Promise<DAASearchBenchmark | null> {
    try {
      const res = await fetch(`${API_BASE}/daa/search-benchmark?q=${encodeURIComponent(q)}`, {
        headers: buildHeaders(),
      });
      if (res.ok) return await res.json();
    } catch (err) {
      console.warn('Failed to fetch search benchmark:', err);
    }
    return null;
  },

  async getDAAMergeSort(sortBy: string = 'date'): Promise<DAAMergeSortResult | null> {
    try {
      const res = await fetch(`${API_BASE}/daa/merge-sort?sortBy=${encodeURIComponent(sortBy)}`, {
        headers: buildHeaders(),
      });
      if (res.ok) return await res.json();
    } catch (err) {
      console.warn('Failed to fetch merge sort demo:', err);
    }
    return null;
  },

  async getDAALcsCompare(textA: string, textB: string): Promise<DAALcsResult | null> {
    try {
      const res = await fetch(`${API_BASE}/daa/lcs-compare?textA=${encodeURIComponent(textA)}&textB=${encodeURIComponent(textB)}`, {
        headers: buildHeaders(),
      });
      if (res.ok) return await res.json();
    } catch (err) {
      console.warn('Failed to fetch LCS comparison:', err);
    }
    return null;
  },

  async getDAABipartiteMatching(threshold: number = 0.40): Promise<DAABipartiteResult | null> {
    try {
      const res = await fetch(`${API_BASE}/daa/bipartite-matching?threshold=${threshold}`, {
        headers: buildHeaders(),
      });
      if (res.ok) return await res.json();
    } catch (err) {
      console.warn('Failed to fetch bipartite matching:', err);
    }
    return null;
  },

  async getDAAGreedyMatching(threshold: number = 0.40): Promise<DAAGreedyResult | null> {
    try {
      const res = await fetch(`${API_BASE}/daa/greedy-matching?threshold=${threshold}`, {
        headers: buildHeaders(),
      });
      if (res.ok) return await res.json();
    } catch (err) {
      console.warn('Failed to fetch greedy matching:', err);
    }
    return null;
  },
};
