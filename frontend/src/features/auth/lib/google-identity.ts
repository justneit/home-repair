/**
 * Minimal loader for Google Identity Services ("Sign in with Google" button). The script is loaded
 * on demand from Google; it returns an ID token (credential) that the backend verifies.
 */
const SCRIPT_SRC = 'https://accounts.google.com/gsi/client';

interface GoogleAccountsId {
  initialize(options: {
    client_id: string;
    callback: (response: { credential: string }) => void;
    ux_mode?: 'popup' | 'redirect';
  }): void;
  renderButton(element: HTMLElement, options: Record<string, unknown>): void;
}

declare global {
  interface Window {
    google?: { accounts: { id: GoogleAccountsId } };
  }
}

export type GoogleButtonText = 'signin_with' | 'signup_with' | 'continue_with';

let scriptPromise: Promise<void> | null = null;
let initializedClientId: string | null = null;
let currentCallback: ((credential: string) => void) | null = null;

function loadScript(): Promise<void> {
  scriptPromise ??= new Promise<void>((resolve, reject) => {
    const script = document.createElement('script');
    script.src = SCRIPT_SRC;
    script.async = true;
    script.defer = true;
    script.onload = () => resolve();
    script.onerror = () => {
      scriptPromise = null;
      reject(new Error('Google Identity Services could not be loaded'));
    };
    document.head.appendChild(script);
  });
  return scriptPromise;
}

/** Renders Google's button into `element`; `onCredential` receives the ID token. */
export async function renderGoogleButton(
  element: HTMLElement,
  clientId: string,
  text: GoogleButtonText,
  onCredential: (credential: string) => void,
): Promise<void> {
  await loadScript();
  const id = window.google?.accounts.id;
  if (!id) throw new Error('Google Identity Services is unavailable');
  currentCallback = onCredential;
  if (initializedClientId !== clientId) {
    id.initialize({
      client_id: clientId,
      callback: (response) => currentCallback?.(response.credential),
      ux_mode: 'popup',
    });
    initializedClientId = clientId;
  }
  id.renderButton(element, {
    type: 'standard',
    theme: 'outline',
    size: 'large',
    shape: 'rectangular',
    text,
    logo_alignment: 'center',
    locale: 'vi',
    width: Math.min(Math.max(element.clientWidth, 200), 400),
  });
}
