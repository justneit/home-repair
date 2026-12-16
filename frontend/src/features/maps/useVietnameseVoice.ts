import { useEffect, useRef, useState } from 'react';

export function useVietnameseVoice(message: string | null, cue: string | null) {
  const [enabled, setEnabled] = useState(false);
  const [voice, setVoice] = useState<SpeechSynthesisVoice>();
  const last = useRef({ cue: '', time: -Infinity });
  const active = useRef<SpeechSynthesisUtterance | null>(null);

  useEffect(() => {
    if (!('speechSynthesis' in window) || !('SpeechSynthesisUtterance' in window)) return;
    const synth = window.speechSynthesis;
    const load = () =>
      setVoice(
        synth.getVoices().find((item) => item.localService && /^vi(?:[-_]|$)/iu.test(item.lang)),
      );
    load();
    synth.addEventListener('voiceschanged', load);
    return () => synth.removeEventListener('voiceschanged', load);
  }, []);

  useEffect(() => {
    if (!enabled || !voice) return;
    const synth = window.speechSynthesis;
    const stop = () => {
      if (!active.current) return;
      active.current = null;
      synth.cancel();
    };
    const visibility = () => {
      if (document.hidden) stop();
    };
    document.addEventListener('visibilitychange', visibility);
    return () => {
      document.removeEventListener('visibilitychange', visibility);
      stop();
    };
  }, [enabled, voice]);

  useEffect(() => {
    if (!enabled || !voice || document.hidden) return;
    if (!message || !cue) {
      if (active.current) {
        active.current = null;
        window.speechSynthesis.cancel();
      }
      return;
    }
    if (
      last.current.cue === cue ||
      performance.now() - last.current.time < 6_000 ||
      window.speechSynthesis.speaking ||
      window.speechSynthesis.pending
    )
      return;
    const utterance = new SpeechSynthesisUtterance(message);
    utterance.lang = 'vi-VN';
    utterance.voice = voice;
    utterance.onend = utterance.onerror = () => {
      if (active.current === utterance) active.current = null;
    };
    active.current = utterance;
    last.current = { cue, time: performance.now() };
    window.speechSynthesis.speak(utterance);
  }, [cue, enabled, message, voice]);

  return { enabled, available: Boolean(voice), toggle: () => setEnabled((value) => !value) };
}
