import { useState } from 'react';
import { Button } from '@/components/ui/button';
import type { WorkerBooking } from '@/features/bookings/types';
import { coordinates } from '@/features/maps/location';
import { MapPanel } from '@/features/maps/MapPanel';

export function BookingMapPreview({ booking }: { booking: WorkerBooking }) {
  const [open, setOpen] = useState(false);
  const point = coordinates(booking.destination?.latitude, booking.destination?.longitude);
  if (!point)
    return <p className="text-sm text-muted-foreground">Địa chỉ này chưa có ghim trên bản đồ.</p>;
  return (
    <div className="grid justify-items-start gap-2">
      <Button variant="outline" aria-expanded={open} onClick={() => setOpen(!open)}>
        {open ? 'Đóng bản đồ' : 'Xem điểm hẹn trên bản đồ'}
      </Button>
      {open && (
        <>
          <p className="text-xs text-muted-foreground">Nhà cung cấp bản đồ nhận vùng đang xem.</p>
          <MapPanel destination={point} className="h-64 w-full" />
        </>
      )}
    </div>
  );
}
