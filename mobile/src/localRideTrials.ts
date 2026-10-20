export interface TrialPort {
  pending(): Promise<{ identifier: string; data: unknown }[]>;
  cancel(identifier: string): Promise<void>;
  schedule(rideId: string): Promise<void>;
}

// Only pending local DEMO trials belong to this controller; delivered/remote alerts remain separate.
export class LocalRideTrials {
  private writes: Promise<void> = Promise.resolve();
  constructor(private readonly port: TrialPort) {}
  private enqueue(action: () => Promise<void>) {
    const next = this.writes.then(action);
    this.writes = next.catch(() => {});
    return next;
  }
  private async cancelPending() {
    const pending = await this.port.pending();
    await Promise.all(pending.filter(item => item.data !== null && typeof item.data === 'object' && 'type' in item.data && item.data.type === 'DEMO_RIDE_OPEN').map(item => this.port.cancel(item.identifier)));
  }
  schedule(rideId: string) {
    return this.enqueue(async () => {
      await this.cancelPending();
      await this.port.schedule(rideId);
    });
  }
  cancel() { return this.enqueue(() => this.cancelPending()); }
}
