import { useId } from 'react';
import { Label } from '@/components/ui/label';

/** Up to five JPEG/PNG images (metadata is removed by the server). */
export function EvidencePicker({
  files,
  onChange,
}: {
  files: File[];
  onChange: (files: File[]) => void;
}) {
  const id = useId();
  return (
    <div className="grid gap-1.5">
      <Label htmlFor={id}>Ảnh bằng chứng (tối đa 5 ảnh JPEG/PNG)</Label>
      <input
        id={id}
        type="file"
        multiple
        accept="image/jpeg,image/png"
        className="text-sm file:mr-3 file:rounded-lg file:border file:bg-card file:px-3 file:py-1.5"
        onChange={(event) => onChange(Array.from(event.target.files ?? []).slice(0, 5))}
      />
      {files.length > 0 && (
        <p className="text-xs text-muted-foreground">{files.length} ảnh đã chọn</p>
      )}
    </div>
  );
}
