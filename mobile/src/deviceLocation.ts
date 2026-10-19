import type { BoardLocation } from './locationEvidence';
// Browser verification must not silently collect the Mac's location.
export async function readBoardLocation(): Promise<{ location: BoardLocation; observedAt: string } | null> { return null; }
