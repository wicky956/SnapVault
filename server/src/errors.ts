/** An error whose message can be shown to the person as it is. */
export class UserError extends Error {
  readonly status: number;

  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}
