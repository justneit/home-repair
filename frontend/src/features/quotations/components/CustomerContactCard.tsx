import { MapPin, Phone, UserRound } from 'lucide-react';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import type { CustomerContact } from '@/features/quotations/types';

/** Exact contact, only available to the worker whose quotation was accepted. */
export function CustomerContactCard({ contact }: { contact: CustomerContact }) {
  return (
    <Card>
      <CardHeader>
        <CardTitle as="h2" className="text-lg">
          Liên hệ khách hàng
        </CardTitle>
        <CardDescription>Chỉ dùng để liên hệ và thực hiện công việc này.</CardDescription>
      </CardHeader>
      <CardContent>
        <ul className="grid gap-3 text-sm">
          <li className="flex items-start gap-2">
            <UserRound className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden="true" />
            <span className="wrap-anywhere">{contact.contactName}</span>
          </li>
          <li className="flex items-start gap-2">
            <Phone className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden="true" />
            <a
              href={`tel:${contact.contactPhone}`}
              className="font-semibold underline-offset-4 outline-none hover:underline focus-visible:ring-[3px] focus-visible:ring-ring/40"
            >
              {contact.contactPhone}
            </a>
          </li>
          <li className="flex items-start gap-2">
            <MapPin className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden="true" />
            <span className="wrap-anywhere">
              {contact.streetAddress}, {contact.wardName}, {contact.provinceName}
              {contact.notes && (
                <span className="block text-muted-foreground">{contact.notes}</span>
              )}
            </span>
          </li>
        </ul>
      </CardContent>
    </Card>
  );
}
