/** Error codes mirror Firebase HttpsError codes so the function layer can map them 1:1. */
export type DomainErrorCode =
  | "unauthenticated"
  | "invalid-argument"
  | "not-found"
  | "permission-denied"
  | "already-exists"
  | "resource-exhausted"
  | "failed-precondition";

export class DomainError extends Error {
  constructor(
    public readonly code: DomainErrorCode,
    message: string,
    public readonly details?: unknown,
  ) {
    super(message);
    this.name = "DomainError";
  }
}

export const invalid = (message: string, details?: unknown): DomainError =>
  new DomainError("invalid-argument", message, details);
