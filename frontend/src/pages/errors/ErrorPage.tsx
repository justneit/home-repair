import type { LucideIcon } from 'lucide-react';
import { Link } from 'react-router';
import { BrandLogo } from '@/components/BrandLogo';
import { IconTile } from '@/components/IconTile';
import { buttonVariants } from '@/components/ui/button';

interface ErrorPageProps {
  code: string;
  title: string;
  description: string;
  icon: LucideIcon;
  embedded?: boolean;
}

export function ErrorPage({ code, title, description, icon, embedded }: ErrorPageProps) {
  const card = (
    <div className="grid w-full max-w-lg justify-items-center gap-5 rounded-3xl border bg-card p-8 text-center sm:p-12">
      <IconTile icon={icon} tone="primary" size="lg" />
      <p className="font-heading text-sm font-bold tracking-[0.2em] text-muted-foreground">
        {code}
      </p>
      <h1 className="text-2xl font-bold sm:text-3xl">{title}</h1>
      <p className="text-muted-foreground">{description}</p>
      <Link to="/" className={buttonVariants({ className: 'mt-2' })}>
        Về trang chủ
      </Link>
    </div>
  );

  if (embedded) {
    return <div className="flex justify-center py-8">{card}</div>;
  }

  return (
    <div className="flex min-h-svh flex-col bg-background">
      <header className="mx-auto flex h-20 w-full max-w-6xl items-center px-4 sm:px-6">
        <BrandLogo />
      </header>
      <main className="flex flex-1 items-center justify-center px-4 pb-20">{card}</main>
    </div>
  );
}
