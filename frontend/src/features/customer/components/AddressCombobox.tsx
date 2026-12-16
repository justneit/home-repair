import { Check, ChevronDown, MapPin, type LucideIcon } from 'lucide-react';
import { useEffect, useRef, useState, type ComponentProps, type KeyboardEvent } from 'react';
import { Input } from '@/components/ui/input';
import { cn } from '@/lib/utils';

type Option = { id: string; label: string };

export function AddressCombobox<T extends Option>({
  options,
  selectedId,
  icon: Icon = MapPin,
  disclosure,
  status,
  onSelect,
  onOpen,
  onDismiss,
  id,
  className,
  onBlur,
  ...inputProps
}: Omit<ComponentProps<'input'>, 'onSelect'> & {
  id: string;
  options: T[];
  selectedId?: string;
  icon?: LucideIcon;
  disclosure?: boolean;
  status?: string;
  onSelect: (option: T) => void;
  onOpen?: () => void;
  onDismiss?: () => void;
}) {
  const [open, setOpen] = useState(false);
  const [activeId, setActiveId] = useState<string>();
  const active = options.findIndex((option) => option.id === activeId);
  const listId = `${id}-options`;
  const expanded = open && (options.length > 0 || Boolean(status));
  const activeRef = useRef<HTMLLIElement>(null);

  useEffect(() => {
    if (expanded && active >= 0) activeRef.current?.scrollIntoView?.({ block: 'nearest' });
  }, [active, activeId, expanded]);

  function show() {
    if (!open) {
      setOpen(true);
      onOpen?.();
    }
  }

  function close() {
    setOpen(false);
    setActiveId(undefined);
    onDismiss?.();
  }

  function select(option: T) {
    close();
    onSelect(option);
  }

  function handleKey(event: KeyboardEvent<HTMLInputElement>) {
    if (event.nativeEvent.isComposing) return;
    switch (event.key) {
      case 'ArrowDown':
      case 'ArrowUp': {
        if (!disclosure && !options.length) return;
        event.preventDefault();
        show();
        const next =
          event.key === 'ArrowDown'
            ? Math.min(active + 1, options.length - 1)
            : active < 0
              ? options.length - 1
              : Math.max(active - 1, 0);
        setActiveId(options[next]?.id);
        break;
      }
      case 'Enter':
        if (expanded && active >= 0) {
          event.preventDefault();
          select(options[active]);
        } else if (open && disclosure) {
          event.preventDefault();
          close();
        }
        break;
      case 'Escape':
        if (open) {
          event.preventDefault();
          event.stopPropagation();
          close();
        }
        break;
    }
  }

  return (
    <div className="relative min-w-0">
      <Icon
        aria-hidden="true"
        className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-primary"
      />
      <Input
        {...inputProps}
        id={id}
        role="combobox"
        aria-autocomplete="list"
        aria-expanded={expanded}
        aria-controls={expanded ? listId : undefined}
        aria-activedescendant={expanded && active >= 0 ? `${listId}-${active}` : undefined}
        className={cn('pl-9', disclosure && 'pr-9', className)}
        onFocus={show}
        onClick={show}
        onKeyDown={handleKey}
        onChange={(event) => {
          show();
          setActiveId(undefined);
          inputProps.onChange?.(event);
        }}
        onBlur={(event) => {
          close();
          onBlur?.(event);
        }}
      />
      {disclosure && (
        <ChevronDown
          aria-hidden="true"
          className={cn(
            'pointer-events-none absolute top-1/2 right-3 size-4 -translate-y-1/2 text-muted-foreground',
            expanded && 'rotate-180',
          )}
        />
      )}
      {expanded && (
        <div className="absolute inset-x-0 top-full z-20 mt-1.5 overflow-hidden rounded-xl border bg-card text-card-foreground">
          <ul
            id={listId}
            role="listbox"
            aria-label={inputProps['aria-label'] ?? 'Gợi ý tên đường'}
            className={cn(
              'max-h-56 overflow-y-auto overscroll-contain',
              options.length > 0 && 'space-y-0.5 p-1.5',
            )}
          >
            {options.map((option, index) => {
              const selected = option.id === selectedId;
              return (
                <li
                  key={option.id}
                  id={`${listId}-${index}`}
                  ref={index === active ? activeRef : undefined}
                  role="option"
                  aria-selected={active >= 0 ? index === active : selected}
                  className={cn(
                    'flex min-h-10 cursor-pointer items-center justify-between gap-2 rounded-lg px-3 py-2 text-sm font-medium wrap-anywhere hover:bg-accent',
                    selected && 'bg-highlight/30 text-highlight-foreground',
                    index === active && 'bg-accent outline-1 -outline-offset-1 outline-primary/40',
                  )}
                  onMouseDown={(event) => event.preventDefault()}
                  onClick={() => select(option)}
                >
                  <span>{option.label}</span>
                  {selected && <Check className="size-4 shrink-0" aria-hidden="true" />}
                </li>
              );
            })}
          </ul>
          {options.length === 0 && (
            <p role="status" className="px-3 py-3 text-sm text-muted-foreground">
              {status}
            </p>
          )}
        </div>
      )}
    </div>
  );
}
