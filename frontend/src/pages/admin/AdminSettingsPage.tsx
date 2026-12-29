import { MatchingSettings } from '@/features/matching/MatchingSettings';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Info } from 'lucide-react';
import { useId, useState, type FormEvent } from 'react';
import { PageHeader } from '@/components/PageHeader';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { adminApi, adminKeys, type Setting } from '@/features/admin/api';
import { LinkButton, QueryState, StatusBadge } from '@/features/admin/components/AdminBits';
import { SETTING_GROUP, SETTING_LABEL, SETTING_UNIT } from '@/features/admin/labels';
import { DataTable, ErrorText } from '@/features/finance/components/FinanceBits';
import { formatDateTime } from '@/features/service-requests/lib/labels';

export function AdminSettingsPage() {
  const settings = useQuery({ queryKey: adminKeys.settings, queryFn: adminApi.settings });
  const [historyKey, setHistoryKey] = useState('');
  const history = useQuery({
    queryKey: adminKeys.settingHistory(historyKey),
    queryFn: () => adminApi.settingHistory(historyKey),
  });
  const groups = Object.entries(
    (settings.data ?? []).reduce<Record<string, Setting[]>>((all, setting) => {
      (all[setting.group] ??= []).push(setting);
      return all;
    }, {}),
  );

  return (
    <div className="grid gap-6">
      <PageHeader
        eyebrow="Cài đặt & nhật ký"
        title="Cài đặt hệ thống"
        description="Thay đổi có hiệu lực cho các thao tác mới, không áp dụng ngược cho dữ liệu đã phát sinh. Mỗi thay đổi lưu giá trị cũ, giá trị mới, lý do và người thực hiện."
      />
      <MatchingSettings />
      <Card>
        <CardHeader>
          <CardTitle as="h2" className="text-lg">
            Chính sách tài chính
          </CardTitle>
        </CardHeader>
        <CardContent className="grid gap-3 text-sm">
          <p className="text-muted-foreground">
            Tỷ lệ hoa hồng, hạn mức và thời hạn công nợ, mức nạp và rút tối thiểu, thời gian quyết
            toán, phí rút tiền và phí hủy được quản lý theo phiên bản trong mục Tài chính. Hóa đơn
            đã phát hành giữ chính sách tại thời điểm phát hành.
          </p>
          <LinkButton to="/admin/finance/policy">Mở chính sách tài chính</LinkButton>
        </CardContent>
      </Card>
      <Alert>
        <Info aria-hidden="true" />
        <p className="text-sm">
          Khóa thanh toán, khóa JWT, thông tin cơ sở dữ liệu và cấu hình hạ tầng không được quản lý
          tại đây. Với các mục có dấu “Giảm có hiệu lực dần”, khi giảm giá trị, giá trị cũ vẫn áp
          dụng cho đến khi hết thời hạn cũ — tránh xóa dữ liệu ngoài dự kiến; tin nhắn của khiếu nại
          đang mở luôn được giữ.
        </p>
      </Alert>
      <QueryState query={settings} label="cài đặt" />
      {groups.map(([group, items]) => (
        <section key={group} className="grid gap-3">
          <h2 className="text-lg font-bold">{SETTING_GROUP[group] ?? group}</h2>
          <div className="grid gap-4 lg:grid-cols-2">
            {items.map((setting) => (
              <SettingCard
                key={setting.key}
                setting={setting}
                onHistory={() => setHistoryKey(setting.key)}
              />
            ))}
          </div>
        </section>
      ))}
      <section className="grid gap-3" aria-labelledby="settings-history">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 id="settings-history" className="text-lg font-bold">
            Lịch sử thay đổi{' '}
            {historyKey ? `· ${SETTING_LABEL[historyKey]?.label ?? historyKey}` : ''}
          </h2>
          {historyKey && (
            <Button variant="ghost" size="sm" onClick={() => setHistoryKey('')}>
              Xem tất cả
            </Button>
          )}
        </div>
        <QueryState query={history} label="lịch sử thay đổi" />
        {history.data && (
          <DataTable
            rows={history.data}
            rowKey={(row) => row.id}
            empty="Chưa có thay đổi."
            columns={[
              { header: 'Cài đặt', cell: (row) => SETTING_LABEL[row.key]?.label ?? row.key },
              { header: 'Giá trị', cell: (row) => `${row.previousValue} → ${row.newValue}` },
              { header: 'Lý do', cell: (row) => row.reason },
              { header: 'Quản trị viên', cell: (row) => row.adminName ?? '—' },
              { header: 'Hiệu lực từ', cell: (row) => formatDateTime(row.effectiveAt) },
            ]}
          />
        )}
      </section>
    </div>
  );
}

function SettingCard({ setting, onHistory }: { setting: Setting; onHistory: () => void }) {
  const id = useId();
  const client = useQueryClient();
  const [value, setValue] = useState(String(setting.value));
  const [reason, setReason] = useState('');
  const [invalid, setInvalid] = useState('');
  const meta = SETTING_LABEL[setting.key];
  const unit = SETTING_UNIT[setting.unit] ?? setting.unit;
  const mutation = useMutation({
    mutationFn: () =>
      adminApi.changeSetting(setting.key, {
        value: Number(value),
        expectedVersion: setting.version,
        reason: reason.trim(),
      }),
    onSuccess: () => {
      setReason('');
      void client.invalidateQueries({ queryKey: adminKeys.settings });
      void client.invalidateQueries({ queryKey: ['admin-system', 'settings', 'history'] });
    },
  });
  function submit(event: FormEvent) {
    event.preventDefault();
    const number = Number(value);
    if (!Number.isInteger(number) || number < setting.min || number > setting.max) {
      setInvalid(`Nhập số nguyên từ ${setting.min} đến ${setting.max}.`);
      return;
    }
    if (number === setting.value) {
      setInvalid('Giá trị không thay đổi.');
      return;
    }
    if (reason.trim().length < 10) {
      setInvalid('Nhập lý do (ít nhất 10 ký tự).');
      return;
    }
    setInvalid('');
    mutation.mutate();
  }
  return (
    <Card>
      <CardHeader className="gap-1">
        <CardTitle as="h3" className="text-base">
          {meta?.label ?? setting.key}
        </CardTitle>
        <p className="text-sm text-muted-foreground">{meta?.hint}</p>
        <div className="flex flex-wrap gap-1.5">
          <StatusBadge
            label={setting.overridden ? 'Đã tùy chỉnh' : 'Mặc định'}
            tone={setting.overridden ? 'info' : 'muted'}
          />
          {setting.lenientOnDecrease && <StatusBadge label="Giảm có hiệu lực dần" tone="muted" />}
        </div>
      </CardHeader>
      <CardContent>
        <form onSubmit={submit} className="grid gap-3" noValidate>
          <div className="grid gap-1.5">
            <Label htmlFor={`${id}-value`}>
              Giá trị ({unit}; {setting.min}–{setting.max}; mặc định {setting.defaultValue})
            </Label>
            <Input
              id={`${id}-value`}
              type="number"
              min={setting.min}
              max={setting.max}
              value={value}
              onChange={(event) => setValue(event.target.value)}
            />
          </div>
          <div className="grid gap-1.5">
            <Label htmlFor={`${id}-reason`}>Lý do thay đổi</Label>
            <Textarea
              id={`${id}-reason`}
              value={reason}
              maxLength={500}
              rows={2}
              onChange={(event) => setReason(event.target.value)}
            />
          </div>
          {invalid && (
            <p role="alert" className="text-sm text-destructive-strong">
              {invalid}
            </p>
          )}
          <ErrorText error={mutation.error} />
          {mutation.isSuccess && (
            <p role="status" className="flex items-center gap-1.5 text-sm text-success-strong">
              <CheckCircle2 className="size-4" aria-hidden="true" /> Đã lưu.
            </p>
          )}
          <p className="text-xs text-muted-foreground">
            {setting.updatedAt
              ? `Cập nhật ${formatDateTime(setting.updatedAt)} bởi ${setting.updatedBy ?? '—'}`
              : 'Chưa thay đổi.'}
          </p>
          <div className="flex flex-wrap gap-2">
            <Button type="submit" size="sm" disabled={mutation.isPending}>
              Lưu thay đổi
            </Button>
            <Button type="button" size="sm" variant="ghost" onClick={onHistory}>
              Lịch sử
            </Button>
          </div>
        </form>
      </CardContent>
    </Card>
  );
}
