import { useEffect, useId, useRef, useState, type KeyboardEvent } from 'react';
import { Button } from '@/components/ui/button';
import { QUOTATION_SORT_OPTIONS as options } from '@/features/quotations/lib/labels';
import type { QuotationSort } from '@/features/quotations/types';
import { cn } from '@/lib/utils';

export function QuotationSortPicker({
  value,
  onChange,
}: {
  value: QuotationSort;
  onChange: (value: QuotationSort) => void;
}) {
  const id = useId();
  const trigger = useRef<HTMLButtonElement>(null);
  const selected = options.findIndex((option) => option.value === value);
  const [active, setActive] = useState<number | null>(null);
  const open = active !== null;
  const current = useRef<HTMLLIElement>(null);

  useEffect(() => {
    if (open) current.current?.scrollIntoView?.({ block: 'nearest' });
  }, [active, open]);

  function choose(index: number) {
    setActive(null);
    onChange(options[index].value);
  }

  function handleKey(event: KeyboardEvent<HTMLButtonElement>) {
    switch (event.key) {
      case 'ArrowDown':
      case 'ArrowUp':
        event.preventDefault();
        setActive(
          active === null
            ? selected
            : Math.max(
                0,
                Math.min(options.length - 1, active + (event.key === 'ArrowDown' ? 1 : -1)),
              ),
        );
        break;
      case 'Home':
      case 'End':
        event.preventDefault();
        setActive(event.key === 'Home' ? 0 : options.length - 1);
        break;
      case 'Escape':
        if (open) {
          event.preventDefault();
          event.stopPropagation();
          setActive(null);
        }
        break;
      case 'Enter':
      case ' ':
        event.preventDefault();
        if (active === null) setActive(selected);
        else choose(active);
        break;
    }
  }

  return (
    <div className="relative w-72 max-w-full">
      <Button
        ref={trigger}
        variant="outline"
        role="combobox"
        aria-expanded={open}
        aria-controls={open ? id : undefined}
        aria-labelledby={id + '-label'}
        aria-activedescendant={open ? id + '-' + active : undefined}
        className="h-auto min-h-10 w-full justify-start gap-4 px-4 py-2 text-sm whitespace-normal aria-expanded:border-primary aria-expanded:bg-secondary"
        onKeyDown={handleKey}
        onClick={() => {
          trigger.current?.focus();
          setActive(open ? null : selected);
        }}
        onBlur={() => setActive(null)}
      >
        <span
          id={id + '-label'}
          className="shrink-0 border-r border-primary/20 pr-3 text-xs font-medium"
        >
          Sắp xếp
        </span>
        <span className="flex-1 text-center">{options[selected].label}</span>
      </Button>
      {open && (
        <ul
          id={id}
          role="listbox"
          aria-labelledby={id + '-label'}
          onMouseDown={(event) => event.preventDefault()}
          className="absolute top-full right-0 z-20 mt-2 grid max-h-[min(22rem,55dvh)] w-full gap-1 overflow-y-auto overscroll-contain rounded-xl border border-primary/20 bg-card p-1.5 text-sm"
        >
          {options.map((option, index) => (
            <li
              key={option.value}
              id={id + '-' + index}
              role="option"
              aria-selected={index === selected}
              ref={index === active ? current : undefined}
              className={cn(
                'flex min-h-10 cursor-pointer items-center justify-center rounded-lg px-3 py-2 text-center font-medium hover:bg-accent',
                index === active &&
                  index !== selected &&
                  'bg-accent outline-1 -outline-offset-1 outline-primary/40',
                index === selected &&
                  'bg-highlight/40 font-semibold text-highlight-foreground hover:bg-highlight/60',
              )}
              onClick={() => choose(index)}
            >
              {option.label}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
