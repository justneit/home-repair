import {
  ArrowLeft,
  ArrowUp,
  CornerUpLeft,
  CornerUpRight,
  MapPin,
  RotateCcw,
  Copy,
  LocateFixed,
  MapPinCheck,
  Phone,
  RefreshCw,
  Volume2,
  VolumeX,
} from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { Button, buttonVariants } from '@/components/ui/button';
import type { WorkerBooking } from '@/features/bookings/types';
import { ChatServiceLink } from '@/features/chat/ChatLinks';
import { AccountFeedback } from '@/features/customer/components/AccountFeedback';
import { coordinates } from '@/features/maps/location';
import { motorcycleRouting, routingAvailable } from '@/features/maps/providers';
import { MapPanel } from '@/features/maps/MapPanel';
import { useNavigation } from '@/features/maps/useNavigation';
import { useVietnameseVoice } from '@/features/maps/useVietnameseVoice';

const etaFormat = new Intl.DateTimeFormat('vi-VN', {
  hour: '2-digit',
  minute: '2-digit',
  timeZone: 'Asia/Ho_Chi_Minh',
});

function formatDistance(metres: number) {
  return metres >= 1_000
    ? `${(metres / 1_000).toLocaleString('vi-VN', { maximumFractionDigits: 1 })} km`
    : `${Math.round(metres / 10) * 10} m`;
}

export function WorkerNavigation({
  booking,
  pending,
  error,
  onReturn,
  onArrive,
}: {
  booking: WorkerBooking;
  pending: boolean;
  error: unknown;
  onReturn: () => void;
  onArrive: () => void;
}) {
  const [enabled, setEnabled] = useState(false);
  const [follow, setFollow] = useState(true);
  const [recenter, setRecenter] = useState(0);
  const [copyStatus, setCopyStatus] = useState('');
  const heading = useRef<HTMLHeadingElement>(null);
  const dialog = useRef<HTMLDialogElement>(null);
  const point = coordinates(booking.destination?.latitude, booking.destination?.longitude);
  const contact = booking.customerContact;
  const canRoute = Boolean(point && routingAvailable);
  const nav = useNavigation(point, canRoute && enabled);
  const { progress } = nav;
  const next = progress?.next;
  const direction = progress?.modifier ?? '';
  let ManeuverIcon = next ? ArrowUp : MapPin;
  if (direction.includes('left')) ManeuverIcon = CornerUpLeft;
  if (direction.includes('right')) ManeuverIcon = CornerUpRight;
  if (direction === 'uturn') ManeuverIcon = RotateCcw;
  if (nav.near || progress?.type === 'arrive') ManeuverIcon = MapPin;
  const nearTurn = !nav.status && progress && progress.toNext <= 120;
  const voice = useVietnameseVoice(
    nav.near ? 'Bạn đã ở gần điểm hẹn.' : nearTurn && next ? `Sắp tới, ${next}` : null,
    nav.near ? 'near' : nearTurn && next ? progress.cue : null,
  );
  const address = contact
    ? [contact.streetAddress, contact.wardName, contact.provinceName].join(', ')
    : '';
  const arrival =
    progress && nav.fix ? etaFormat.format(nav.fix.time + progress.seconds * 1_000) : '';

  useEffect(() => {
    const element = dialog.current;
    element?.showModal();
    heading.current?.focus();
    return () => element?.close();
  }, []);

  async function copyAddress() {
    try {
      await navigator.clipboard.writeText(address);
      setCopyStatus('Đã sao chép địa chỉ.');
    } catch {
      setCopyStatus('Không thể sao chép tự động. Bạn có thể chọn và sao chép địa chỉ bên dưới.');
    }
  }

  return (
    <dialog
      ref={dialog}
      aria-label="Dẫn đường đến điểm hẹn"
      onCancel={(event) => {
        event.preventDefault();
        onReturn();
      }}
      className="fixed inset-0 m-0 h-dvh max-h-none w-full max-w-none overflow-y-auto overscroll-contain bg-background text-foreground"
    >
      <div className="mx-auto flex min-h-dvh w-full max-w-6xl flex-col gap-3 px-3 pt-[max(0.75rem,env(safe-area-inset-top))] pb-[max(0.75rem,env(safe-area-inset-bottom))] sm:p-5">
        <header className="flex flex-wrap items-center justify-between gap-2">
          <Button variant="ghost" className="-ml-2" onClick={onReturn}>
            <ArrowLeft aria-hidden="true" /> Chi tiết lịch hẹn
          </Button>
          <h1 ref={heading} tabIndex={-1} className="text-base font-bold">
            Dẫn đường
          </h1>
        </header>

        <div className="flex min-h-24 items-center gap-4 rounded-2xl bg-primary p-4 text-primary-foreground sm:p-5">
          <ManeuverIcon className="size-8 shrink-0" aria-hidden="true" />
          <div className="min-w-0">
            <p className="text-sm font-semibold">
              {nav.near
                ? 'Gần điểm hẹn'
                : next && progress
                  ? formatDistance(progress.toNext)
                  : 'Điểm hẹn dịch vụ'}
            </p>
            <p className="text-xl font-bold wrap-anywhere sm:text-2xl">
              {nav.near
                ? 'Kiểm tra địa chỉ và xác nhận khi đã đến'
                : (next ?? (progress ? 'Kiểm tra điểm hẹn' : 'Đường đến khách hàng'))}
            </p>
          </div>
        </div>

        <div className="grid gap-2">
          {enabled && nav.status && (
            <p role="status" className="text-sm text-muted-foreground">
              {nav.status}
            </p>
          )}
          {!point && (
            <p role="status" className="text-sm text-muted-foreground">
              Lịch hẹn này chưa có ghim điểm đến. Bạn có thể mở Google Maps bằng địa chỉ bên dưới.
            </p>
          )}
          {point && !routingAvailable && (
            <p role="status" className="text-sm text-muted-foreground">
              Dịch vụ tìm đường chưa được cấu hình. Bản đồ vẫn hiển thị ghim điểm hẹn.
            </p>
          )}
          {point && !enabled && (
            <p className="text-sm text-muted-foreground">
              Nhà cung cấp bản đồ nhận vùng đang xem.
              {canRoute &&
                ' Khi bật GPS, dịch vụ tìm đường nhận vị trí của bạn và điểm hẹn để tính tuyến. Homivo không lưu lịch sử GPS.'}
            </p>
          )}
          {canRoute && !enabled && (
            <Button variant="default" className="w-fit" onClick={() => setEnabled(true)}>
              <LocateFixed aria-hidden="true" /> Bật GPS và dẫn đường
            </Button>
          )}
        </div>

        {point && (
          <div className="grid flex-1 gap-2 sm:grid-rows-[1fr_auto]">
            <MapPanel
              destination={point}
              worker={nav.fix?.point}
              heading={nav.fix?.heading}
              line={nav.route?.line}
              follow={follow}
              recenter={recenter}
              onPan={() => setFollow(false)}
              className="h-[42dvh] min-h-64 sm:h-full sm:min-h-[42dvh]"
            />
            {enabled && (
              <div className="flex flex-wrap gap-2">
                <Button
                  variant="outline"
                  size="sm"
                  aria-pressed={follow}
                  onClick={() => {
                    setFollow(true);
                    setRecenter((value) => value + 1);
                  }}
                >
                  <LocateFixed aria-hidden="true" /> Về vị trí
                </Button>
                <Button variant="outline" size="sm" onClick={nav.refresh} disabled={nav.loading}>
                  <RefreshCw aria-hidden="true" /> {nav.fix ? 'Tải lại tuyến đường' : 'Thử lại GPS'}
                </Button>
                {voice.available ? (
                  <Button
                    variant="outline"
                    size="sm"
                    aria-pressed={voice.enabled}
                    onClick={voice.toggle}
                  >
                    {voice.enabled ? (
                      <Volume2 aria-hidden="true" />
                    ) : (
                      <VolumeX aria-hidden="true" />
                    )}{' '}
                    Giọng nói
                  </Button>
                ) : (
                  <p className="self-center text-xs text-muted-foreground">
                    Thiết bị chưa có giọng đọc tiếng Việt.
                  </p>
                )}
              </div>
            )}
          </div>
        )}

        {progress && (
          <dl className="grid grid-cols-3 gap-2 rounded-xl border bg-card p-3 text-sm">
            <div>
              <dt className="text-muted-foreground">Còn lại</dt>
              <dd className="text-lg font-bold">{formatDistance(progress.remaining)}</dd>
            </div>
            <div>
              <dt className="text-muted-foreground">Thời gian</dt>
              <dd className="text-lg font-bold">{Math.ceil(progress.seconds / 60)} phút</dd>
            </div>
            <div>
              <dt className="text-muted-foreground">Dự kiến đến</dt>
              <dd className="text-lg font-bold">{arrival}</dd>
            </div>
          </dl>
        )}
        {enabled && (
          <p className="text-xs text-muted-foreground">
            Tuyến {motorcycleRouting ? 'xe máy' : 'ô tô'}. Thời gian ước tính theo dữ liệu bản đồ,
            chưa tính giao thông trực tiếp.
          </p>
        )}
        {contact && (
          <div className="grid gap-2 rounded-xl border bg-card p-3">
            <p className="text-sm font-semibold wrap-anywhere">{address}</p>
            {contact.notes && (
              <p className="text-sm wrap-anywhere text-muted-foreground">{contact.notes}</p>
            )}
            <div className="flex flex-wrap items-center gap-2">
              <a
                href={`tel:${contact.contactPhone}`}
                className={buttonVariants({ variant: 'outline', size: 'sm' })}
              >
                <Phone aria-hidden="true" /> Gọi khách
              </a>
              <ChatServiceLink requestId={booking.request.id} bookingId={booking.id} />
              <Button variant="outline" size="sm" onClick={() => void copyAddress()}>
                <Copy aria-hidden="true" /> Sao chép địa chỉ
              </Button>
              <a
                target="_blank"
                rel="noopener noreferrer"
                aria-label="Mở trong Google Maps và chia sẻ điểm đến với Google"
                href={`https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(point ? `${point.latitude},${point.longitude}` : address)}`}
                className={buttonVariants({ variant: 'ghost', size: 'sm' })}
              >
                Mở trong Google Maps
              </a>
            </div>
            {copyStatus && (
              <p role="status" className="text-xs text-muted-foreground">
                {copyStatus}
              </p>
            )}
          </div>
        )}

        {Boolean(error) && <AccountFeedback error={error} />}
        {booking.actions.includes('ARRIVE') && (
          <div className="sticky bottom-0 bg-background pt-1 pb-1">
            <Button
              className="w-full"
              variant="highlight"
              size="lg"
              disabled={pending}
              onClick={onArrive}
            >
              <MapPinCheck aria-hidden="true" />{' '}
              {pending ? 'Đang xác nhận…' : 'Xác nhận đã đến nơi'}
            </Button>
          </div>
        )}
      </div>
    </dialog>
  );
}
