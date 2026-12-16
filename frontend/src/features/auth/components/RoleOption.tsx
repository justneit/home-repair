import type { LucideIcon } from 'lucide-react';
import type { ComponentProps } from 'react';

interface RoleOptionProps extends Omit<ComponentProps<'input'>, 'type'> {
  title: string;
  description: string;
  icon: LucideIcon;
}

/** Radio button rendered as a selectable card; keyboard behaviour is the native radio group's. */
export function RoleOption({ title, description, icon: Icon, ...inputProps }: RoleOptionProps) {
  return (
    <label className="group flex cursor-pointer items-start gap-3 rounded-2xl border bg-card p-4 transition-colors hover:border-primary/40 has-checked:border-primary has-checked:bg-highlight/20 has-focus-visible:ring-[3px] has-focus-visible:ring-ring/40">
      <input type="radio" className="sr-only" {...inputProps} />
      <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-secondary text-primary transition-colors group-has-checked:bg-highlight group-has-checked:text-highlight-foreground">
        <Icon className="size-5" aria-hidden="true" />
      </span>
      <span className="grid gap-1">
        <span className="text-sm font-semibold">{title}</span>
        <span className="text-sm text-muted-foreground">{description}</span>
      </span>
    </label>
  );
}
