import { act, render, screen } from '@testing-library/react';
import { HomierRegistrationSteps } from './HomierRegistrationSteps';

it('reveals the connector once the timeline scrolls into view', () => {
  let notify: (ratio: number) => void;
  const disconnect = vi.fn();
  vi.stubGlobal(
    'IntersectionObserver',
    class {
      constructor(callback: IntersectionObserverCallback) {
        notify = (ratio) =>
          callback(
            [{ isIntersecting: ratio > 0, intersectionRatio: ratio } as IntersectionObserverEntry],
            this as unknown as IntersectionObserver,
          );
      }
      observe() {}
      disconnect = disconnect;
    },
  );
  try {
    render(<HomierRegistrationSteps />);
    const list = screen.getByRole('list');
    act(() => notify(0.1));
    expect(list).toHaveClass(
      'motion-safe:max-lg:before:scale-y-0',
      'motion-safe:lg:before:scale-x-0',
    );
    act(() => notify(0.4));
    expect(list.className).not.toContain('scale-');
    expect(disconnect).toHaveBeenCalled();
  } finally {
    vi.unstubAllGlobals();
  }
});
