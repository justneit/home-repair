import { AlertTriangle } from 'lucide-react';
import { Link } from 'react-router';
import { Alert } from '@/components/ui/alert';
import { buttonVariants } from '@/components/ui/button';
import { ISSUE_LABEL } from '@/features/quotations/lib/labels';
import type { JobEligibility } from '@/features/quotations/types';

/** Explains why the job list is empty for this worker and where to fix it. */
export function EligibilityNotice({ eligibility }: { eligibility: JobEligibility }) {
  if (eligibility.eligible) return null;
  return (
    <Alert variant="warning" role="status">
      <AlertTriangle aria-hidden="true" />
      <div className="grid justify-items-start gap-2">
        <p className="font-semibold">Bạn chưa nhận được việc mới</p>
        <ul className="list-disc pl-4">
          {eligibility.issues.map((issue) => (
            <li key={issue}>{ISSUE_LABEL[issue] ?? issue}</li>
          ))}
        </ul>
        <Link to="/worker/profile" className={buttonVariants({ variant: 'outline', size: 'sm' })}>
          Cập nhật hồ sơ
        </Link>
      </div>
    </Alert>
  );
}
