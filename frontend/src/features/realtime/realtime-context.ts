import { createContext, useContext } from 'react';

export type TextCommand = {
  conversationId: number;
  quotationId: number;
  clientId: string;
  body: string;
};
export type SendText = (command: TextCommand) => Promise<boolean>;

export const RealtimeContext = createContext<{ connected: boolean; sendText: SendText }>({
  connected: false,
  sendText: async () => false,
});

export function useRealtime() {
  return useContext(RealtimeContext);
}
