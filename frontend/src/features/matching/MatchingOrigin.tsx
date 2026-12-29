import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Button } from '@/components/ui/button';
import { Card, CardHeader, CardTitle, CardContent } from '@/components/ui/card';
import { apiClient } from '@/services/api-client';

const path = '/v1/worker/matching-origin';
export function MatchingOrigin() {
  const cache = useQueryClient();
  const query = useQuery({
    queryKey: [path],
    queryFn: async () => (await apiClient.get<boolean>(path)).data,
  });
  const update = useMutation({
    mutationFn: async (save: boolean) => {
      if (!save) return apiClient.delete(path);
      const { coords } = await new Promise<GeolocationPosition>((resolve, reject) =>
        navigator.geolocation.getCurrentPosition(resolve, reject, {
          timeout: 15000,
          maximumAge: 0,
          enableHighAccuracy: true,
        }),
      );
      if (coords.accuracy > 1000) throw new Error();
      return apiClient.put(path, {
        latitude: Number(coords.latitude.toFixed(2)),
        longitude: Number(coords.longitude.toFixed(2)),
      });
    },
    onSuccess: (_, save) => cache.setQueryData([path], save),
  });
  return (
    <Card>
      <CardHeader>
        <CardTitle as="h2" className="text-lg">
          Điểm xuất phát của HomiPro
        </CardTitle>
      </CardHeader>
      <CardContent className="grid gap-3 text-sm">
        <p>
          Tùy chọn chia sẻ vị trí hiện tại khi bạn ở điểm xuất phát. Homivo lưu tọa độ làm tròn đến
          0,01 độ để tính điểm. Khách chỉ thấy khoảng cách ước tính. Bạn có thể cập nhật hoặc xóa
          bất cứ lúc nào.
        </p>
        {query.isError ? (
          <Button variant="outline" onClick={() => void query.refetch()}>
            Không tải được trạng thái. Thử lại
          </Button>
        ) : query.isPending ? (
          'Đang tải…'
        ) : (
          <>
            <p role="status">{query.data ? 'Đã lưu điểm xuất phát.' : 'Chưa chia sẻ vị trí.'}</p>
            <div className="flex flex-wrap gap-2">
              <Button
                variant="outline"
                disabled={update.isPending}
                onClick={() => update.mutate(true)}
              >
                {update.isPending
                  ? 'Đang xử lý…'
                  : query.data
                    ? 'Cập nhật vị trí'
                    : 'Dùng vị trí hiện tại'}
              </Button>
              {query.data && (
                <Button
                  variant="ghost"
                  disabled={update.isPending}
                  onClick={() => update.mutate(false)}
                >
                  Xóa vị trí
                </Button>
              )}
            </div>
          </>
        )}
        {update.isError && (
          <p role="alert">
            Không thể cập nhật. Hãy kiểm tra kết nối, quyền và độ chính xác của vị trí.
          </p>
        )}
      </CardContent>
    </Card>
  );
}
