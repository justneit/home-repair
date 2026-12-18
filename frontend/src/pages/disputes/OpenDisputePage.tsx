import { useMutation, useQuery } from '@tanstack/react-query';
import { Info } from 'lucide-react';
import { useId, useState, type FormEvent } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { NativeSelect } from '@/components/ui/native-select';
import { Textarea } from '@/components/ui/textarea';
import { QueryState } from '@/features/admin/components/AdminBits';
import { DISPUTE_CATEGORY } from '@/features/admin/labels';
import { disputeKeys, disputesApi, type Side } from '@/features/disputes/api';
import { ErrorText } from '@/features/finance/components/FinanceBits';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { EvidencePicker } from './EvidencePicker';

/** /customer/disputes/new?bookingId= and /worker/disputes/new?bookingId= */
export function OpenDisputePage({ side }: { side: Side }) {
  const bookingId = Number(useSearchParams()[0].get('bookingId'));
  const navigate = useNavigate();
  const id = useId();
  const [category, setCategory] = useState('');
  const [description, setDescription] = useState('');
  const [desired, setDesired] = useState('');
  const [suspend, setSuspend] = useState(false);
  const [files, setFiles] = useState<File[]>([]);
  const [invalid, setInvalid] = useState('');
  const eligibility = useQuery({
    queryKey: disputeKeys.eligibility(side, bookingId),
    queryFn: () => disputesApi.eligibility(side, bookingId),
    enabled: bookingId > 0,
  });
  const mutation = useMutation({
    mutationFn: () =>
      disputesApi.open(
        side,
        {
          bookingId,
          category,
          description: description.trim(),
          desiredOutcome: desired.trim() || undefined,
          suspendService: suspend,
        },
        files,
      ),
    onSuccess: (data) => void navigate(`/${side}/disputes/${data.summary.id}`),
  });
  function submit(event: FormEvent) {
    event.preventDefault();
    if (!category) return setInvalid('Chọn loại khiếu nại.');
    if (description.trim().length < 20) return setInvalid('Mô tả ít nhất 20 ký tự.');
    setInvalid('');
    mutation.mutate();
  }
  const data = eligibility.data;
  const available =
    data?.categories.filter((value) => !data.activeCategories.includes(value)) ?? [];

  return (
    <div className="grid max-w-2xl gap-6">
      <PageHeader
        title="Gửi khiếu nại"
        description={`Lịch hẹn #${bookingId}. Quản trị viên xem xét khách quan ý kiến và bằng chứng của cả hai bên.`}
      />
      {!bookingId && <p role="alert">Thiếu mã lịch hẹn.</p>}
      <QueryState query={eligibility} label="điều kiện khiếu nại" />
      {data && !data.open && (
        <Alert variant="warning">
          <Info aria-hidden="true" />
          <p>Lịch hẹn này không còn trong thời hạn khiếu nại.</p>
        </Alert>
      )}
      {data && data.open && (
        <form onSubmit={submit} className="grid gap-4 rounded-2xl border bg-card p-5" noValidate>
          {data.filingDeadline && (
            <p className="text-sm text-muted-foreground">
              Hạn gửi khiếu nại: {formatDateTime(data.filingDeadline)}
            </p>
          )}
          {data.activeCategories.length > 0 && (
            <p className="text-sm text-muted-foreground">
              Đang có khiếu nại cho:{' '}
              {data.activeCategories.map((value) => DISPUTE_CATEGORY[value] ?? value).join(', ')}.{' '}
              <Link to={`/${side}/disputes`} className="text-primary hover:underline">
                Xem khiếu nại
              </Link>
            </p>
          )}
          <div className="grid gap-1.5">
            <Label htmlFor={`${id}-category`}>Loại khiếu nại</Label>
            <NativeSelect
              id={`${id}-category`}
              value={category}
              onChange={(event) => setCategory(event.target.value)}
            >
              <option value="">Chọn loại</option>
              {available.map((value) => (
                <option key={value} value={value}>
                  {DISPUTE_CATEGORY[value] ?? value}
                </option>
              ))}
            </NativeSelect>
          </div>
          <div className="grid gap-1.5">
            <Label htmlFor={`${id}-description`}>Mô tả sự việc (20–2000 ký tự)</Label>
            <Textarea
              id={`${id}-description`}
              rows={5}
              value={description}
              maxLength={2000}
              onChange={(event) => setDescription(event.target.value)}
            />
          </div>
          <div className="grid gap-1.5">
            <Label htmlFor={`${id}-desired`}>
              Bạn mong muốn được giải quyết thế nào? (tùy chọn)
            </Label>
            <Input
              id={`${id}-desired`}
              value={desired}
              maxLength={500}
              onChange={(event) => setDesired(event.target.value)}
            />
          </div>
          {data.canSuspendService && (
            <label className="flex items-start gap-2 text-sm">
              <input
                type="checkbox"
                className="mt-0.5 size-4 accent-primary"
                checked={suspend}
                onChange={(event) => setSuspend(event.target.checked)}
              />
              <span>
                Tạm dừng dịch vụ trong khi chờ xử lý
                <span className="block text-xs text-muted-foreground">
                  Lịch hẹn chuyển sang “Đang khiếu nại”; quản trị viên sẽ quyết định tiếp tục, chốt
                  chi phí hoặc dừng dịch vụ.
                </span>
              </span>
            </label>
          )}
          <EvidencePicker files={files} onChange={setFiles} />
          {invalid && (
            <p role="alert" className="text-sm text-destructive-strong">
              {invalid}
            </p>
          )}
          <ErrorText error={mutation.error} />
          <Button
            type="submit"
            className="justify-self-start"
            disabled={mutation.isPending || available.length === 0}
          >
            {mutation.isPending ? 'Đang gửi…' : 'Gửi khiếu nại'}
          </Button>
        </form>
      )}
    </div>
  );
}
