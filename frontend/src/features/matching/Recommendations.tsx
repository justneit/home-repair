import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { ArrowUpRight, Check, ChevronDown, MapPin, Sparkles, Star, UserRound } from 'lucide-react';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { apiClient } from '@/services/api-client';

export interface Match {
  profileId: number;
  name: string;
  category: string;
  quotationId: number | null;
  score: number;
  rating: number | null;
  reviews: number;
  completed: number;
  distanceKm: number | null;
  reasons: string[];
  factors: Record<
    'skill' | 'distance' | 'reputation' | 'availability' | 'experience',
    number | null
  >;
}

export function MatchRating({ match }: { match: Match }) {
  return (
    <span className="inline-flex items-center gap-1">
      <Star aria-hidden="true" className="size-3.5 fill-current text-warning-strong" />
      {match.rating == null
        ? 'Chưa có đánh giá'
        : match.rating.toLocaleString('vi-VN') + ' / 5 (' + match.reviews + ' đánh giá)'}
    </span>
  );
}

export function Explanation({ match, recommended }: { match: Match; recommended?: boolean }) {
  return (
    <details className="group rounded-xl bg-secondary px-3 text-sm">
      <summary className="flex min-h-11 cursor-pointer list-none flex-wrap items-center gap-x-3 gap-y-1 rounded-lg py-2 [&::-webkit-details-marker]:hidden">
        {recommended && (
          <span className="inline-flex items-center gap-1.5 font-semibold text-success-strong">
            <Sparkles aria-hidden="true" className="size-4" />
            Homivo đề xuất
          </span>
        )}
        <span className="font-semibold tabular-nums">
          Phù hợp {match.score.toLocaleString('vi-VN')}/100
        </span>
        <span className="ml-auto inline-flex items-center gap-1 text-xs font-semibold">
          Vì sao?
          <ChevronDown aria-hidden="true" className="size-4 group-open:rotate-180" />
        </span>
      </summary>
      <ul className="grid gap-2 border-t py-3">
        {match.reasons.map((reason) => (
          <li key={reason} className="flex items-start gap-2">
            <Check className="mt-0.5 size-4 shrink-0 text-success-strong" aria-hidden="true" />
            {reason}
          </li>
        ))}
        {!match.completed && <li>Chưa có việc cùng dịch vụ đã hoàn thành trên Homivo.</li>}
      </ul>
    </details>
  );
}

export function MatchDistance({ match }: { match: Match }) {
  if (match.distanceKm == null) return null;
  return (
    <span className="inline-flex items-center gap-1" title="Khoảng cách đường chim bay">
      <MapPin className="size-3.5" aria-hidden="true" />
      {match.distanceKm === 0 ? 'Dưới 1 km' : 'Khoảng ' + match.distanceKm + ' km'}
    </span>
  );
}

export function Recommendations({ id, quotedProfiles }: { id: number; quotedProfiles: number[] }) {
  const query = useQuery({
    queryKey: ['matching', id],
    queryFn: async () =>
      (await apiClient.get<Match[]>('/v1/customer/service-requests/' + id + '/recommendations'))
        .data,
    refetchInterval: 60000,
  });
  // The quote and recommendation lists refresh independently.
  const workers =
    query.data?.filter((m) => m.quotationId == null && !quotedProfiles.includes(m.profileId)) ?? [];
  if (query.isSuccess && !workers.length && (quotedProfiles.length || query.data.length))
    return null;
  return (
    <Card className="gap-4">
      <CardHeader className="px-4 sm:px-6">
        <CardTitle as="h2" className="text-lg">
          {quotedProfiles.length ? 'Thợ phù hợp khác' : 'Thợ phù hợp với yêu cầu'}
        </CardTitle>
        <p className="text-sm text-muted-foreground">
          Bạn có thể chọn những thợ này khi họ gửi báo giá.
        </p>
      </CardHeader>
      <CardContent className="px-4 sm:px-6">
        {query.isPending ? (
          <AccountLoading>Đang tìm thợ…</AccountLoading>
        ) : query.isError ? (
          <AccountFeedback error={query.error} retry={() => void query.refetch()} />
        ) : !workers.length ? (
          <p className="text-sm">Hiện chưa có thợ phù hợp để đề xuất.</p>
        ) : (
          <ol className="divide-y">
            {workers.map((m) => (
              <li key={m.profileId} className="grid gap-3 py-4 first:pt-0 last:pb-0">
                <div className="flex items-center gap-3">
                  <span className="grid size-10 shrink-0 place-items-center rounded-full bg-secondary">
                    <UserRound className="size-5" aria-hidden="true" />
                  </span>
                  <div className="min-w-0">
                    <Link
                      className="inline-flex items-center gap-1 font-semibold wrap-anywhere underline-offset-4 hover:underline"
                      to={'/workers/' + m.profileId}
                    >
                      {m.name}
                      <ArrowUpRight className="size-4 shrink-0" aria-hidden="true" />
                    </Link>
                    <div className="mt-1 flex flex-wrap gap-x-3 gap-y-1 text-sm text-muted-foreground">
                      <MatchRating match={m} />
                      <MatchDistance match={m} />
                    </div>
                  </div>
                </div>
                <Explanation match={m} />
              </li>
            ))}
          </ol>
        )}
      </CardContent>
    </Card>
  );
}
