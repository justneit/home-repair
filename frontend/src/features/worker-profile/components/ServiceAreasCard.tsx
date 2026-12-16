import { useQuery } from '@tanstack/react-query';
import { MapPin, Plus, X } from 'lucide-react';
import { useState } from 'react';
import { IconTile } from '@/components/IconTile';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Label } from '@/components/ui/label';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { LocationPicker } from '@/features/customer/components/LocationPicker';
import { profileKeys, workerProfileApi, type ServiceArea } from '../api/worker-profile-api';
import { useProfileMutation } from '../api/use-profile-mutation';
import { getApiError } from '@/features/auth/lib/error-messages';

export function ServiceAreasCard({ areas }: { areas: ServiceArea[] }) {
  const [draft, setDraft] = useState<ServiceArea[]>();
  const [province, setProvince] = useState('');
  const [ward, setWard] = useState('');
  const selected = draft ?? areas.filter((area) => area.provinceCode !== null);
  const legacy = areas.filter((area) => area.provinceCode === null);
  const provinces = useQuery({
    queryKey: profileKeys.provinces,
    queryFn: workerProfileApi.provinces,
    staleTime: Infinity,
  });
  const wards = useQuery({
    queryKey: profileKeys.wards(province),
    queryFn: () => workerProfileApi.wards(province),
    enabled: Boolean(province),
    staleTime: Infinity,
  });
  const update = useProfileMutation(workerProfileApi.updateAreas);
  const provinceName = provinces.data?.find((item) => item.code === province)?.name;
  const wardName = wards.data?.find((item) => item.code === ward)?.name;
  const duplicate = selected.some(
    (area) => area.provinceCode === province && (!area.wardCode || area.wardCode === ward),
  );
  const pickerError = provinces.error || wards.error;

  const add = () => {
    if (!provinceName || duplicate) return;
    setDraft([
      ...selected.filter((area) => ward || area.provinceCode !== province),
      {
        provinceCode: province,
        wardCode: ward || null,
        name: wardName ? `${wardName}, ${provinceName}` : provinceName,
      },
    ]);
    setWard('');
    update.reset();
  };

  return (
    <Card>
      <CardHeader>
        <div className="flex items-center gap-3">
          <IconTile icon={MapPin} />
          <CardTitle as="h2">Khu vực phục vụ</CardTitle>
        </div>
        <CardDescription>
          Chọn từ 1 đến 10 khu vực. Bỏ trống phường, xã để phục vụ toàn tỉnh, thành phố.
        </CardDescription>
      </CardHeader>
      <CardContent className="grid gap-4">
        {legacy.length > 0 && (
          <p className="text-sm text-muted-foreground">
            Khu vực đã khai trong hồ sơ: {legacy.map((area) => area.name).join(', ')}. Chọn và lưu
            khu vực bên dưới để hiển thị trên hồ sơ công khai.
          </p>
        )}
        {selected.length ? (
          <ul className="flex flex-wrap gap-2" aria-label="Khu vực đã chọn">
            {selected.map((area, index) => (
              <li key={`${area.provinceCode}-${area.wardCode}`}>
                <Button
                  variant="outline"
                  className="h-auto min-h-10 max-w-full whitespace-normal"
                  aria-label={`Bỏ ${area.name}`}
                  disabled={update.isPending}
                  onClick={() => {
                    setDraft(selected.filter((_, current) => current !== index));
                    update.reset();
                  }}
                >
                  {area.name}
                  <X aria-hidden="true" />
                </Button>
              </li>
            ))}
          </ul>
        ) : (
          <p className="text-sm text-muted-foreground">Chưa chọn khu vực công khai.</p>
        )}
        {(provinces.isPending || (province && wards.isPending)) && (
          <AccountLoading>Đang tải danh sách khu vực…</AccountLoading>
        )}
        <AccountFeedback
          error={pickerError}
          retry={
            pickerError
              ? () => (provinces.isError ? provinces.refetch() : wards.refetch())
              : undefined
          }
        />
        <div className="grid min-w-0 gap-3 sm:grid-cols-2">
          <div className="grid min-w-0 gap-2">
            <Label htmlFor="worker-province">Tỉnh, thành phố</Label>
            <LocationPicker
              id="worker-province"
              label="Tỉnh, thành phố"
              icon={MapPin}
              selected={province}
              locations={provinces.data ?? []}
              placeholder="Chọn tỉnh, thành phố"
              disabled={!provinces.data || update.isPending}
              onSelect={(code) => {
                setProvince(code);
                setWard('');
              }}
              inputRef={() => {}}
              onBlur={() => {}}
            />
          </div>
          <div className="grid min-w-0 gap-2">
            <Label htmlFor="worker-ward">Phường, xã (không bắt buộc)</Label>
            <LocationPicker
              key={province}
              id="worker-ward"
              label="Phường, xã"
              icon={MapPin}
              selected={ward}
              locations={wards.data ?? []}
              placeholder="Toàn tỉnh, thành phố"
              disabled={!wards.data || update.isPending}
              onSelect={setWard}
              inputRef={() => {}}
              onBlur={() => {}}
            />
          </div>
        </div>
        <AccountFeedback
          error={update.error}
          message={
            getApiError(update.error)?.fieldErrors?.areas ??
            (update.isSuccess ? 'Đã lưu khu vực phục vụ.' : undefined)
          }
        />
        <div className="flex flex-wrap gap-3">
          <Button
            variant="outline"
            onClick={add}
            disabled={!provinceName || duplicate || selected.length >= 10 || update.isPending}
          >
            <Plus aria-hidden="true" />
            Thêm khu vực
          </Button>
          {ward && (
            <Button variant="ghost" onClick={() => setWard('')} disabled={update.isPending}>
              Chọn toàn tỉnh, thành phố
            </Button>
          )}
          <Button
            disabled={!draft || !selected.length || update.isPending}
            onClick={() => {
              update.mutate(
                selected.flatMap(({ provinceCode, wardCode }) =>
                  provinceCode ? [{ provinceCode, wardCode }] : [],
                ),
                {
                  onSuccess: () => setDraft(undefined),
                },
              );
            }}
          >
            {update.isPending ? 'Đang lưu…' : 'Lưu khu vực'}
          </Button>
        </div>
      </CardContent>
    </Card>
  );
}
