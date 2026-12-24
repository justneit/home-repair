import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { ServiceGallery } from './ServiceGallery';

it('loops forward across the seam without duplicate tab stops and pauses on interaction', () => {
  const motion = new EventTarget() as MediaQueryList;
  Object.defineProperty(motion, 'matches', { value: false, configurable: true });
  vi.stubGlobal('matchMedia', () => motion);
  const frames = new Map<number, FrameRequestCallback>();
  let id = 0;
  vi.stubGlobal('requestAnimationFrame', (fn: FrameRequestCallback) => {
    frames.set(++id, fn);
    return id;
  });
  vi.stubGlobal('cancelAnimationFrame', (key: number) => frames.delete(key));
  function tick(time: number) {
    const callbacks = [...frames.values()];
    frames.clear();
    callbacks.forEach((fn) => fn(time));
  }
  try {
    const items = ['Điện dân dụng', 'Sửa khóa'].map((name, id) => ({
      id,
      name,
      description: null,
      active: true,
      displayOrder: id,
    }));
    render(
      <MemoryRouter>
        <ServiceGallery items={items} getHref={(id) => '/service/' + id} />
      </MemoryRouter>,
    );
    const track = screen.getByRole('list');
    expect(screen.getAllByRole('link')).toHaveLength(2);
    const copy = track.children[2];
    expect(copy.querySelector('a')).toHaveAttribute('tabindex', '-1');
    expect(copy.querySelector('a')).toHaveAttribute('href', '/service/0');
    vi.spyOn(copy, 'getBoundingClientRect').mockReturnValue(new DOMRect(560, 0, 260, 320));
    fireEvent.resize(window);
    track.scrollLeft = 559;
    tick(100);
    tick(150);
    expect(track.scrollLeft).toBeCloseTo(1);
    tick(200);
    expect(track.scrollLeft).toBeCloseTo(3);
    fireEvent.pointerDown(track);
    tick(250);
    expect(track.scrollLeft).toBeCloseTo(3);
    fireEvent.pointerUp(track);
    Object.defineProperty(motion, 'matches', { value: true });
    motion.dispatchEvent(new Event('change'));
    tick(300);
    tick(350);
    expect(track.scrollLeft).toBeCloseTo(3);
  } finally {
    vi.unstubAllGlobals();
  }
});
