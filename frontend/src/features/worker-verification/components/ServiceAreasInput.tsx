import { useQuery } from '@tanstack/react-query';
import { X } from 'lucide-react';
import { useState } from 'react';
import { Button } from '@/components/ui/button';
import { Label } from '@/components/ui/label';
import { normalizeAddressSearch } from '@/features/customer/address-search';
import { AddressCombobox } from '@/features/customer/components/AddressCombobox';
import {
  verificationKeys,
  workerVerificationApi,
  type RegistrationArea,
} from '@/features/worker-verification/api/worker-verification-api';
import { MAX_SERVICE_AREAS } from '@/features/worker-verification/schemas/worker-schemas';

function indexAreas(areas: RegistrationArea[]) {
  return areas.map(({ name, provinceCode, wardCode }) => ({
    id: wardCode ?? provinceCode,
    label: name,
    provinceCode,
    wardCode,
    search: normalizeAddressSearch(name),
  }));
}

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

  const {
    data: areas = [],
    isPending,
    isError,
    refetch,
  } = useQuery({
    queryKey: verificationKeys.areas,
    queryFn: workerVerificationApi.listAreas,
    staleTime: Infinity,
    select: indexAreas,
  });
  const selected = areas.filter((area) => value.includes(area.label));
  const covered = new Set(
    selected.filter((area) => !area.wardCode).map((area) => area.provinceCode),
  );
  const term = normalizeAddressSearch(draft);
  const full = value.length >= MAX_SERVICE_AREAS;
  const options = areas
    .filter((area) => {
      if (!term && area.wardCode) return false;
      if (!area.search.includes(term)) return false;
      return !value.includes(area.label) && !covered.has(area.provinceCode);
    })
    .slice(0, 50);

  return (
    <div className="grid min-w-0 gap-2">
      <Label htmlFor={id}>Khu vực phục vụ</Label>
      <p id={`${id}-hint`} className="text-xs text-muted-foreground">
        {full
          ? `Đã đủ ${MAX_SERVICE_AREAS} khu vực. Xóa một khu vực để chọn lại.`
          : `Chọn tối đa ${MAX_SERVICE_AREAS} khu vực. Chọn tỉnh hoặc thành phố nếu bạn phục vụ toàn địa bàn.`}
      </p>
      <AddressCombobox
        id={id}
        aria-label="Khu vực phục vụ"
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? `${id}-hint ${id}-error` : `${id}-hint`}
        placeholder={isPending ? 'Đang tải khu vực…' : 'Tìm tỉnh, thành phố, phường hoặc xã'}
        autoComplete="off"
        value={draft}
        options={options}
        disclosure
        disabled={full || isPending || isError}
        status="Không còn khu vực phù hợp. Hãy thử tên khác."
        onChange={(event) => setDraft(event.target.value)}
        onDismiss={() => setDraft('')}
        onSelect={(area) => {
          const remaining = area.wardCode
            ? value
            : value.filter(
                (name) =>
                  !selected.some(
                    (item) => item.label === name && item.provinceCode === area.provinceCode,
                  ),
              );
          onChange([...remaining, area.label]);
        }}
      />
      {isError && (
        <div
          role="alert"
          className="flex items-center justify-between gap-2 text-sm text-destructive-strong"
        >
          Không tải được danh sách khu vực.
          <Button type="button" variant="outline" onClick={() => void refetch()}>
            Thử lại
          </Button>
        </div>
      )}
      {value.length > 0 && (
        <ul className="flex flex-wrap gap-2" aria-label="Khu vực đã thêm">
          {value.map((area) => (
            <li
              key={area}
              className="inline-flex max-w-full items-center gap-1 rounded-full border border-primary/15 bg-secondary py-1 pr-1 pl-3 text-sm font-medium wrap-anywhere text-secondary-foreground"
            >
              {area}
              <button
                type="button"
                onClick={() => onChange(value.filter((item) => item !== area))}
                aria-label={`Xóa khu vực ${area}`}
                className="grid size-6 shrink-0 place-items-center rounded-full text-muted-foreground outline-none hover:bg-card hover:text-foreground focus-visible:ring-[3px] focus-visible:ring-ring/40"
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
