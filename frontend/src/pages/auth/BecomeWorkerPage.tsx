import { useEffect } from 'react';
import { useLocation } from 'react-router';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { HomierBenefits } from '@/features/landing/components/HomierBenefits';
import { HomierFaq } from '@/features/landing/components/HomierFaq';
import { HomierRegistrationSteps } from '@/features/landing/components/HomierRegistrationSteps';
import { LandingFooter } from '@/features/landing/components/LandingClose';
import { LandingHeader } from '@/features/landing/components/LandingHeader';
import { WorkerRegistrationWizard } from '@/features/worker-verification/components/WorkerRegistrationWizard';

export function BecomeWorkerPage() {
  const { key } = useLocation();

  useEffect(() => {
    document.documentElement.scrollTop = 0;
  }, [key]);

  return (
    <div className="min-h-svh bg-card [&>header]:[--background:var(--worker-intro)]">
      <LandingHeader key={key} />
      <main>
        <div className="bg-linear-to-b from-worker-intro to-card">
          <section className="mx-auto grid max-w-7xl items-center gap-6 px-4 pt-4 pb-8 sm:px-8 sm:pb-12 md:grid-cols-2 lg:gap-12 lg:px-10">
            <div>
              <h1 className="text-4xl leading-[1.08] font-extrabold text-primary lg:text-5xl xl:text-6xl">
                Khởi đầu hành trình mới cùng <span className="block text-success">Homivo</span>
              </h1>
              <p className="mt-5 max-w-lg leading-relaxed text-foreground sm:text-lg">
                Tìm việc sửa chữa gần bạn, chủ động báo giá và chọn lịch làm việc phù hợp.
              </p>
            </div>
            <img
              src="/images/homivo-team.png"
              alt="Đội ngũ thợ Homivo trong đồng phục xanh tại văn phòng"
              width={1362}
              height={1155}
              fetchPriority="high"
              className="h-auto w-full rounded-3xl"
            />
          </section>
        </div>
        <div className="px-4 sm:px-8">
          <Card className="mx-auto max-w-3xl border-border/40 bg-card">
            <CardHeader className="text-center">
              <CardTitle as="h2" className="text-3xl">
                Đăng ký để trở thành Homier
              </CardTitle>
              <CardDescription>
                Hoàn thành hồ sơ để được xác minh và bắt đầu nhận việc.
              </CardDescription>
            </CardHeader>
            <CardContent>
              <WorkerRegistrationWizard />
            </CardContent>
          </Card>
        </div>
        <HomierBenefits />
        <HomierRegistrationSteps />
        <HomierFaq />
      </main>
      <LandingFooter />
    </div>
  );
}
