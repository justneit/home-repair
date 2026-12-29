import { useMutation, useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { apiClient } from '@/services/api-client';
import type { Match } from './Recommendations';

const criteria = {
  skill: 'Chuyên môn',
  distance: 'Khoảng cách',
  reputation: 'Uy tín',
  availability: 'Lịch trống',
  experience: 'Kinh nghiệm',
};
const labels = {
  ...criteria,
  topN: 'Số thợ đề xuất',
  minimum: 'Điểm tối thiểu',
  radiusKm: 'Khoảng cách đạt 0 điểm (km)',
  experienceJobs: 'Số việc đạt tối đa kinh nghiệm',
  maxJobs: 'Giới hạn ca đang giữ lịch (0 là không giới hạn)',
};
type Policy = Record<keyof typeof labels, number>;
type Version = {
  version: number;
  settings: Policy;
  adminId: number | null;
  changedAt: string;
  reason: string;
};
type Run = {
  version: number;
  requestId: number;
  createdAt: string;
  scope: string;
  results: Match[];
};
type Dashboard = { versions: Version[]; runs: Run[]; shown: number; chosen: number };
const path = '/v1/admin/matching';
const keys = Object.keys(labels) as (keyof Policy)[];
const weights = Object.keys(criteria) as (keyof typeof criteria)[];
const limits: Record<keyof Policy, [number, number]> = {
  skill: [0, 100],
  distance: [0, 100],
  reputation: [0, 100],
  availability: [0, 100],
  experience: [0, 100],
  topN: [1, 50],
  minimum: [0, 100],
  radiusKm: [1, 500],
  experienceJobs: [1, 1000],
  maxJobs: [0, 1000],
};

export function MatchingSettings() {
  const query = useQuery({
    queryKey: [path],
    queryFn: async () => (await apiClient.get<Dashboard>(path)).data,
  });
  const data = query.data;
  return (
    <Card>
      <CardHeader>
        <CardTitle as="h2" className="text-lg">
          Đề xuất thợ
        </CardTitle>
      </CardHeader>
      <CardContent className="grid gap-4 text-sm">
        {query.isPending ? (
          <AccountLoading>Đang tải cấu hình…</AccountLoading>
        ) : query.isError ? (
          <AccountFeedback error={query.error} retry={() => void query.refetch()} />
        ) : (
          data && (
            <>
              <p>
                Khách chọn báo giá đứng đầu ở{' '}
                <strong>
                  {data.chosen}/{data.shown}
                </strong>{' '}
                yêu cầu có đề xuất báo giá gần nhất. Tính cả yêu cầu đang chờ chọn.
              </p>
              <PolicyEditor
                key={data.versions[0].version}
                current={data.versions[0]}
                refresh={() => void query.refetch()}
              />
              <details>
                <summary className="cursor-pointer font-semibold">
                  Chi tiết 20 lần xếp hạng gần nhất
                </summary>
                {!data.runs.length && <p>Chưa có dữ liệu.</p>}
                {data.runs.map((run) => (
                  <div
                    className="mt-3 grid gap-2 border-t pt-3"
                    key={run.createdAt + run.scope + run.requestId}
                  >
                    <strong>
                      Yêu cầu #{run.requestId} · {run.scope === 'QUOTES' ? 'Báo giá' : 'Thợ'} · v
                      {run.version} · {formatDateTime(run.createdAt)}
                    </strong>
                    {!run.results.length && 'Không có đề xuất.'}
                    {run.results.map((m) => (
                      <div key={m.profileId}>
                        <p>
                          Thợ #{m.profileId} {m.quotationId && ' · Báo giá #' + m.quotationId} ·{' '}
                          <strong>{m.score}/100</strong>
                        </p>
                        <p className="text-muted-foreground">
                          {weights
                            .map((k) => criteria[k] + ' ' + (m.factors[k] ?? '—'))
                            .join(' · ')}
                        </p>
                      </div>
                    ))}
                  </div>
                ))}
              </details>
              <details>
                <summary className="cursor-pointer font-semibold">Lịch sử cấu hình</summary>
                {data.versions.map((v) => (
                  <div className="mt-3 grid gap-1 border-t pt-3" key={v.version}>
                    <strong>
                      v{v.version} · {formatDateTime(v.changedAt)}{' '}
                      {v.adminId && ' · Quản trị viên #' + v.adminId}
                    </strong>
                    <p className="wrap-anywhere">{v.reason}</p>
                    <p className="text-muted-foreground">
                      {keys.map((k) => labels[k] + ' ' + v.settings[k]).join(' · ')}
                    </p>
                  </div>
                ))}
              </details>
            </>
          )
        )}
      </CardContent>
    </Card>
  );
}

function PolicyEditor({ current, refresh }: { current: Version; refresh: () => void }) {
  const [settings, setSettings] = useState(current.settings);
  const [reason, setReason] = useState('');
  const sum = weights.reduce((s, k) => s + settings[k], 0);
  const valid = sum === 100 && settings.skill + settings.availability + settings.experience > 0;
  const save = useMutation({
    mutationFn: () =>
      apiClient.put(path, { version: current.version, settings, reason: reason.trim() }),
    onSuccess: refresh,
  });
  return (
    <form
      className="grid gap-4"
      onSubmit={(event) => {
        event.preventDefault();
        if (valid) save.mutate();
      }}
    >
      <p>
        Chỉ điều chỉnh đề xuất. Xác minh, vùng phục vụ, lịch hẹn và điều kiện ví luôn bắt buộc.
        Khách vẫn có thể chọn báo giá hợp lệ khác.
      </p>
      <div className="grid items-end gap-3 sm:grid-cols-2 lg:grid-cols-5">
        {keys.map((k) => (
          <Label key={k} className="grid gap-2 leading-5">
            {labels[k]}
            {k in criteria ? ' (%)' : ''}
            <Input
              type="number"
              required
              min={limits[k][0]}
              max={limits[k][1]}
              value={Number.isNaN(settings[k]) ? '' : settings[k]}
              onChange={(e) => setSettings({ ...settings, [k]: e.target.valueAsNumber })}
            />
          </Label>
        ))}
      </div>
      <p role="status">
        Tổng trọng số {Number.isNaN(sum) ? '—' : sum}%
        {!valid &&
          ' · Cần đủ 100% và ít nhất một trọng số dương cho chuyên môn, lịch hoặc kinh nghiệm.'}
      </p>
      <Label className="grid gap-2">
        Lý do thay đổi (10–500 ký tự)
        <Input
          required
          minLength={10}
          maxLength={500}
          value={reason}
          onChange={(e) => setReason(e.target.value)}
        />
      </Label>
      <Button
        className="justify-self-start"
        disabled={!valid || save.isPending || reason.trim().length < 10}
      >
        {save.isPending ? 'Đang lưu…' : 'Lưu cấu hình đề xuất'}
      </Button>
      {save.isError && <AccountFeedback error={save.error} retry={refresh} />}
    </form>
  );
}
