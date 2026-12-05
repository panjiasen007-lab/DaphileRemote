/**
 * 全局轻提示：新的提示会立即替换旧提示，1.5 秒后自动消失。
 */
@ObservedV2
export class AppToastState {
  @Trace visible: boolean = false;
  @Trace message: string = '';
}

export const appToastState: AppToastState = new AppToastState();

let toastTimer: number = -1;

export function appToast(message: string): void {
  appToastState.message = message;
  appToastState.visible = true;
  if (toastTimer >= 0) {
    clearTimeout(toastTimer);
  }
  toastTimer = setTimeout(() => {
    appToastState.visible = false;
    toastTimer = -1;
  }, 1500);
}
