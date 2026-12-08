export function makeQuestion(i: number, overrides: Record<string, unknown> = {}) {
  return {
    id: `q${i}`,
    text: `Question number ${i}?`,
    category: "personal",
    options: [
      { id: "a", text: `Alpha ${i}` },
      { id: "b", text: `Bravo ${i}` },
      { id: "c", text: `Charlie ${i}` },
      { id: "d", text: `Delta ${i}` },
    ],
    correctOptionId: "b",
    ...overrides,
  };
}

export function makeDraft(n = 5, overrides: Record<string, unknown> = {}) {
  return {
    ownerId: "owner",
    title: "How well do you know me?",
    description: "A fun quiz",
    visibility: "public",
    settings: { allowAnonymous: true, participantDetails: "before", allowAnswerReview: true, showLeaderboard: true },
    questions: Array.from({ length: n }, (_, i) => makeQuestion(i + 1)),
    ...overrides,
  };
}
