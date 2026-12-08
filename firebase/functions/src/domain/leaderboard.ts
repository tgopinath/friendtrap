export interface LeaderboardEntry {
  uid: string;
  points: number;
  perfectCount: number;
  updatedAtMs: number;
}

/** Ranking: points desc, then perfectCount desc, then earlier updatedAt first, then uid for determinism. */
export function compareEntries(a: LeaderboardEntry, b: LeaderboardEntry): number {
  if (b.points !== a.points) return b.points - a.points;
  if (b.perfectCount !== a.perfectCount) return b.perfectCount - a.perfectCount;
  if (a.updatedAtMs !== b.updatedAtMs) return a.updatedAtMs - b.updatedAtMs;
  return a.uid < b.uid ? -1 : a.uid > b.uid ? 1 : 0;
}

export function rankEntries<T extends LeaderboardEntry>(entries: readonly T[]): Array<T & { rank: number }> {
  return [...entries].sort(compareEntries).map((e, i) => ({ ...e, rank: i + 1 }));
}

export interface GlobalBoardTotals {
  points: number;
  quizzesPlayed: number;
  bestScore: number;
  perfectCount: number;
}

/** Applies one counted attempt to a global leaderboard row. */
export function applyAttemptToBoard(prev: Partial<GlobalBoardTotals> | undefined, score: number): GlobalBoardTotals {
  return {
    points: (prev?.points ?? 0) + score,
    quizzesPlayed: (prev?.quizzesPlayed ?? 0) + 1,
    bestScore: Math.max(prev?.bestScore ?? 0, score),
    perfectCount: (prev?.perfectCount ?? 0) + (score === 100 ? 1 : 0),
  };
}

/** Reverses a counted attempt (owner deleted it). bestScore cannot be recomputed and is kept. */
export function removeAttemptFromBoard(prev: Partial<GlobalBoardTotals> | undefined, score: number): GlobalBoardTotals {
  return {
    points: Math.max(0, (prev?.points ?? 0) - score),
    quizzesPlayed: Math.max(0, (prev?.quizzesPlayed ?? 0) - 1),
    bestScore: prev?.bestScore ?? 0,
    perfectCount: Math.max(0, (prev?.perfectCount ?? 0) - (score === 100 ? 1 : 0)),
  };
}

export interface BoardEligibility {
  isRegistered: boolean; // has a users profile and is not an anonymous-auth guest
  isAnonymous: boolean; // participant chose to play anonymously
  hideFromLeaderboard: boolean; // per-attempt choice
  hideFromLeaderboardsSetting: boolean; // privacySettings.hideFromLeaderboards
}

/** Global leaderboards: only registered, non-anonymous participants who did not opt out. */
export function eligibleForGlobalBoards(e: BoardEligibility): boolean {
  return e.isRegistered && !e.isAnonymous && !e.hideFromLeaderboard && !e.hideFromLeaderboardsSetting;
}

/** Per-quiz leaderboard: anonymous, hidden (by participant or owner) attempts are excluded. */
export function eligibleForQuizBoard(a: {
  isAnonymous: boolean;
  hiddenFromLeaderboard: boolean;
  hiddenByOwner: boolean;
}): boolean {
  return !a.isAnonymous && !a.hiddenFromLeaderboard && !a.hiddenByOwner;
}
