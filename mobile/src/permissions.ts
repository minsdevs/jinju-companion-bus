export type Permission = 'location' | 'notifications';
export type PermissionResult = 'granted' | 'denied';
export interface PermissionPort { request(kind: Permission): Promise<PermissionResult> }

// Native adapters belong to device preparation. Mock never opens an OS permission dialog.
export function mockPermissions(result: PermissionResult): PermissionPort {
  return { request: async () => result };
}
