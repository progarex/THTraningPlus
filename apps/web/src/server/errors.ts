export class ApiError extends Error {
  constructor(public status: number, public code: string, public retryable = false) {
    super(code);
  }
}
export function fail(status: number, code: string): never { throw new ApiError(status, code); }
