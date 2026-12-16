import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery } from '@tanstack/react-query';
import { Building2, MapPin } from 'lucide-react';
import { Controller, useForm, useWatch } from 'react-hook-form';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { NativeSelect } from '@/components/ui/native-select';
import { Textarea } from '@/components/ui/textarea';
import { FormField } from '@/features/auth/components/FormField';
import { getApiError } from '@/features/auth/lib/error-messages';
import { fieldA11y } from '@/features/auth/lib/field-a11y';
import { customerApi, type Address } from '@/features/customer/api/customer-api';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { LocationPicker } from '@/features/customer/components/LocationPicker';
import { StreetAddressInput } from '@/features/customer/components/StreetAddressInput';
import {
  addressLabels,
  addressSchema,
  type AddressInput,
} from '@/features/customer/customer-schemas';

import { AddressPinPicker } from '@/features/maps/AddressPinPicker';
import { coordinates, type Coordinates } from '@/features/maps/location';

const contactFields = [
  {
    name: 'contactName',
    label: 'Tên người liên hệ',
    autoComplete: 'name',
    maxLength: 100,
    type: 'text',
  },
  {
    name: 'contactPhone',
    label: 'Số điện thoại liên hệ',
    autoComplete: 'tel',
    maxLength: 40,
    type: 'tel',
  },
] as const;

export function CustomerAddressForm({
  address,
  contact,
  onSaved,
  onCancel,
}: {
  address?: Address;
  contact: { fullName: string; phoneNumber: string };
  onSaved: (message: string, saved: Address) => Promise<void>;
  onCancel: () => void;
}) {
  const {
    register,
    handleSubmit,
    control,
    setValue,
    setError,
    formState: { errors },
  } = useForm<AddressInput>({
    resolver: zodResolver(addressSchema),
    defaultValues: {
      label: address?.label ?? 'HOME',
      contactName: address?.contactName ?? contact.fullName,
      contactPhone: address?.contactPhone ?? contact.phoneNumber,
      provinceCode: address?.provinceCode ?? '',
      wardCode: address?.wardCode ?? '',
      streetAddress: address?.streetAddress ?? '',
      notes: address?.notes ?? '',
      latitude: address?.latitude ?? null,
      longitude: address?.longitude ?? null,
    },
  });
  const provinceCode = useWatch({ control, name: 'provinceCode' });
  const wardCode = useWatch({ control, name: 'wardCode' });
  const [latitude, longitude, street] = useWatch({
    control,
    name: ['latitude', 'longitude', 'streetAddress'],
  });
  function setPin(point: Coordinates | null) {
    setValue('latitude', point?.latitude ?? null, { shouldDirty: true });
    setValue('longitude', point?.longitude ?? null, { shouldDirty: true });
  }

  const provinces = useQuery({
    queryKey: ['customer', 'locations', 'provinces'],
    queryFn: customerApi.provinces,
    staleTime: Infinity,
  });
  const wards = useQuery({
    queryKey: ['customer', 'locations', 'wards', provinceCode],
    queryFn: () => customerApi.wards(provinceCode),
    enabled: Boolean(provinceCode),
    staleTime: Infinity,
  });
  const save = useMutation({
    mutationFn: (values: AddressInput) => customerApi.saveAddress({ id: address?.id, values }),
    onSuccess: (saved) => onSaved(address ? 'Đã cập nhật địa chỉ.' : 'Đã thêm địa chỉ.', saved),
    onError(error) {
      const fieldErrors = getApiError(error)?.fieldErrors;
      if (fieldErrors?.provinceCode)
        setError('provinceCode', { message: fieldErrors.provinceCode });
      if (fieldErrors?.wardCode) setError('wardCode', { message: fieldErrors.wardCode });
    },
  });
  const loadingPlaces = provinces.isPending || (provinceCode !== '' && wards.isPending);
  return (
    <Card>
      <CardHeader>
        <CardTitle as="h2">{address ? 'Chỉnh sửa địa chỉ' : 'Thêm địa chỉ'}</CardTitle>
      </CardHeader>
      <CardContent>
        <form
          noValidate
          className="grid gap-5"
          aria-busy={save.isPending}
          onSubmit={handleSubmit((values) => {
            if (!save.isPending) save.mutate(values);
          })}
        >
          <AccountFeedback error={save.error} />
          <fieldset className="grid min-w-0 gap-4 sm:grid-cols-2" disabled={save.isPending}>
            <div className="sm:col-span-2">
              <FormField id="address-label" label="Loại địa chỉ" error={errors.label?.message}>
                <NativeSelect
                  {...fieldA11y('address-label', errors.label?.message)}
                  {...register('label')}
                >
                  {Object.entries(addressLabels).map(([value, label]) => (
                    <option key={value} value={value}>
                      {label}
                    </option>
                  ))}
                </NativeSelect>
              </FormField>
            </div>
            {contactFields.map(({ name, label, autoComplete, maxLength, type }) => (
              <FormField key={name} id={name} label={label} error={errors[name]?.message}>
                <Input
                  {...fieldA11y(name, errors[name]?.message)}
                  autoComplete={autoComplete}
                  type={type}
                  maxLength={maxLength}
                  {...register(name)}
                />
              </FormField>
            ))}
            <div className="grid min-w-0 gap-4 rounded-xl border bg-background p-3 sm:col-span-2 sm:grid-cols-2 sm:p-4">
              <FormField
                id="address-province"
                label="Tỉnh hoặc thành phố"
                error={errors.provinceCode?.message}
              >
                <Controller
                  control={control}
                  name="provinceCode"
                  render={({ field }) => (
                    <LocationPicker
                      id="address-province"
                      label="Tỉnh hoặc thành phố"
                      icon={Building2}
                      placeholder="Tìm tỉnh hoặc thành phố"
                      locations={provinces.data ?? []}
                      selected={field.value}
                      fallbackName={address?.provinceName}
                      disabled={!provinces.data || save.isPending}
                      error={errors.provinceCode?.message}
                      inputRef={field.ref}
                      onBlur={field.onBlur}
                      onSelect={(code) => {
                        if (code !== field.value) {
                          field.onChange(code);
                          setPin(null);
                          setValue('wardCode', '', { shouldDirty: true });
                        }
                      }}
                    />
                  )}
                />
              </FormField>
              <FormField
                id="address-ward"
                label="Phường, xã hoặc đặc khu"
                error={errors.wardCode?.message}
              >
                <Controller
                  control={control}
                  name="wardCode"
                  render={({ field }) => (
                    <LocationPicker
                      id="address-ward"
                      label="Phường, xã hoặc đặc khu"
                      icon={MapPin}
                      placeholder={
                        provinceCode
                          ? 'Tìm phường, xã hoặc đặc khu'
                          : 'Chọn tỉnh hoặc thành phố trước'
                      }
                      selected={field.value}
                      fallbackName={field.value ? address?.wardName : undefined}
                      locations={wards.data ?? []}
                      disabled={!wards.data || save.isPending}
                      error={errors.wardCode?.message}
                      inputRef={field.ref}
                      onBlur={field.onBlur}
                      onSelect={(code) => {
                        if (code !== field.value) setPin(null);
                        field.onChange(code);
                      }}
                    />
                  )}
                />
              </FormField>
            </div>
            {loadingPlaces && (
              <div className="sm:col-span-2">
                <AccountLoading>Đang tải danh sách khu vực…</AccountLoading>
              </div>
            )}
            {(provinces.isError || wards.isError) && (
              <div className="sm:col-span-2">
                <AccountFeedback
                  error={provinces.error ?? wards.error}
                  message="Chưa tải được danh sách khu vực."
                  retry={() => void (provinces.isError ? provinces.refetch() : wards.refetch())}
                />
              </div>
            )}
            <div className="sm:col-span-2">
              <FormField
                id="address-street"
                label="Địa chỉ cụ thể"
                error={errors.streetAddress?.message}
              >
                <Controller
                  control={control}
                  name="streetAddress"
                  render={({ field }) => (
                    <StreetAddressInput
                      {...fieldA11y('address-street', errors.streetAddress?.message)}
                      ref={field.ref}
                      name={field.name}
                      onBlur={field.onBlur}
                      province={provinceCode}
                      ward={wardCode}
                      value={field.value}
                      onChange={(value) => {
                        if (value !== field.value) setPin(null);
                        field.onChange(value);
                      }}
                      disabled={save.isPending}
                    />
                  )}
                />
              </FormField>
            </div>
            <div className="sm:col-span-2">
              <AddressPinPicker
                point={coordinates(latitude, longitude)}
                addressText={[
                  street,
                  wards.data?.find(({ code }) => code === wardCode)?.name,
                  provinces.data?.find(({ code }) => code === provinceCode)?.name,
                ]
                  .filter(Boolean)
                  .join(', ')}
                onChange={setPin}
              />
            </div>
            <div className="sm:col-span-2">
              <FormField
                id="address-notes"
                label="Chỉ dẫn thêm (không bắt buộc)"
                error={errors.notes?.message}
              >
                <Textarea
                  {...fieldA11y('address-notes', errors.notes?.message)}
                  maxLength={500}
                  placeholder="Ví dụ: vào cổng bên hông tòa nhà"
                  {...register('notes')}
                />
              </FormField>
            </div>
          </fieldset>
          <div className="flex flex-wrap gap-2">
            <Button
              type="submit"
              variant="highlight"
              disabled={save.isPending || loadingPlaces || provinces.isError || wards.isError}
            >
              {save.isPending ? 'Đang lưu…' : 'Lưu địa chỉ'}
            </Button>
            <Button variant="outline" disabled={save.isPending} onClick={onCancel}>
              Hủy
            </Button>
          </div>
        </form>
      </CardContent>
    </Card>
  );
}
