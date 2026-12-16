import { Plus, X } from 'lucide-react';
import { useState } from 'react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { MAX_SERVICE_AREAS } from '@/features/worker-verification/schemas/worker-schemas';

/** Free-text list of areas (district, ward, city) entered one at a time. */
export function ServiceAreasInput({
  value,
  onChange,
  error,
}: {
  value: string[];
  onChange: (areas: string[]) => void;
  error?: string;
}) {
  const [draft, setDraft] = useState('');
  const id = 'serviceAreaInput';

  const add = () => {
    const area = draft.trim().replace(/\s+/g, ' ');
    if (!area) return;
    const exists = value.some(
      (item) => item.toLocaleLowerCase('vi') === area.toLocaleLowerCase('vi'),
    );
    if (!exists && value.length < MAX_SERVICE_AREAS) onChange([...value, area.slice(0, 100)]);
    setDraft('');
  };

  return (
    <div className="grid gap-2">
      <Label htmlFor={id}>Khu vực phục vụ</Label>
      <p id={`${id}-hint`} className="text-xs text-muted-foreground">
        Nhập quận/huyện hoặc thành phố bạn có thể phục vụ, rồi nhấn “Thêm” hoặc Enter.
      </p>
      <div className="flex gap-2">
        <Input
          id={id}
          value={draft}
          maxLength={100}
          placeholder="Ví dụ: Quận 1, TP. Hồ Chí Minh"
          aria-invalid={error ? true : undefined}
          aria-describedby={error ? `${id}-hint ${id}-error` : `${id}-hint`}
          onChange={(event) => setDraft(event.target.value)}
          onKeyDown={(event) => {
            if (event.key === 'Enter') {
              event.preventDefault();
              add();
            }
          }}
        />
        <Button
          type="button"
          variant="outline"
          onClick={add}
          disabled={value.length >= MAX_SERVICE_AREAS}
        >
          <Plus aria-hidden="true" />
          Thêm
        </Button>
      </div>
      {value.length > 0 && (
        <ul className="flex flex-wrap gap-2" aria-label="Khu vực đã thêm">
          {value.map((area) => (
            <li
              key={area}
              className="inline-flex items-center gap-1 rounded-full border border-primary/15 bg-secondary py-1 pr-1 pl-3 text-sm font-medium text-secondary-foreground"
            >
              {area}
              <button
                type="button"
                onClick={() => onChange(value.filter((item) => item !== area))}
                aria-label={`Xóa khu vực ${area}`}
                className="grid size-6 place-items-center rounded-full text-muted-foreground outline-none hover:bg-card hover:text-foreground focus-visible:ring-[3px] focus-visible:ring-ring/40"
              >
                <X className="size-3.5" aria-hidden="true" />
              </button>
            </li>
          ))}
        </ul>
      )}
      {error && (
        <p id={`${id}-error`} className="text-sm text-destructive">
          {error}
        </p>
      )}
    </div>
  );
}
