import { Clock3 } from 'lucide-react';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { IconTile } from '@/components/IconTile';
import type { ReactNode } from 'react';

export function ComingSoon({ children }: { children?: ReactNode }) {
  return (
    <Card>
      <CardHeader>
        <IconTile icon={Clock3} />
        <CardTitle as="h2" className="mt-2">
          Sắp ra mắt
        </CardTitle>
        <CardDescription>Tính năng này đang được phát triển.</CardDescription>
      </CardHeader>
      {children && <CardContent>{children}</CardContent>}
    </Card>
  );
}
