/**
 * [THÊM] Nạp thư viện Google Identity Services (nút "Đăng nhập với Google") đúng MỘT lần cho cả app.
 *
 *   Trang login ─┐
 *                ├─▶ loadGoogleIdentity() ──▶ <script src="accounts.google.com/gsi/client"> (chỉ chèn 1 lần)
 *   Trang đăng ký┘                              │
 *                                               ▼
 *                                   window.google.accounts.id
 *
 * Chỉ nạp khi máy chủ trả googleClientId (GET /api/auth/config), nên app chạy mock / chưa cấu hình Google
 * không tải gì từ Google.
 */
const GSI_SRC = 'https://accounts.google.com/gsi/client';

export interface GoogleCredentialResponse {
  credential: string;
}

export interface GoogleAccountsId {
  initialize(config: {
    client_id: string;
    callback: (response: GoogleCredentialResponse) => void;
    ux_mode?: 'popup' | 'redirect';
    auto_select?: boolean;
    cancel_on_tap_outside?: boolean;
  }): void;
  renderButton(
    parent: HTMLElement,
    options: {
      type?: 'standard' | 'icon';
      theme?: 'outline' | 'filled_blue' | 'filled_black';
      size?: 'large' | 'medium' | 'small';
      text?: 'signin_with' | 'signup_with' | 'continue_with' | 'signin';
      shape?: 'rectangular' | 'pill';
      width?: number;
      locale?: string;
      logo_alignment?: 'left' | 'center';
    },
  ): void;
}

interface GoogleWindow {
  google?: { accounts?: { id?: GoogleAccountsId } };
}

let loading: Promise<GoogleAccountsId> | null = null;

export function loadGoogleIdentity(): Promise<GoogleAccountsId> {
  const existing = (window as GoogleWindow).google?.accounts?.id;
  if (existing) {
    return Promise.resolve(existing);
  }
  loading ??= new Promise<GoogleAccountsId>((resolve, reject) => {
    const script = document.createElement('script');
    script.src = GSI_SRC;
    script.async = true;
    script.defer = true;
    script.onload = () => {
      const id = (window as GoogleWindow).google?.accounts?.id;
      if (id) {
        resolve(id);
      } else {
        reject(new Error('Google Identity Services không khởi tạo được'));
      }
    };
    script.onerror = () => {
      loading = null; // cho phép thử lại ở lần mở trang sau (ví dụ vừa có mạng lại)
      script.remove();
      reject(new Error('Không tải được thư viện đăng nhập Google'));
    };
    document.head.appendChild(script);
  });
  return loading;
}
