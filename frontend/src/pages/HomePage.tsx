import { LandingFinalCta, WorkerRecruitment } from '@/features/landing/components/LandingClose';
import { HowItWorks, WhyHomivo } from '@/features/landing/components/MarketplaceSections';
import { ServiceDiscovery } from '@/features/landing/components/ServiceDiscovery';
import '@/features/landing/landing.css';

export function HomePage() {
  return (
    <div className="[&_h1]:font-sans [&_h2]:font-sans [&_h3]:font-sans">
      <ServiceDiscovery />
      <HowItWorks />
      <div className="benefits-backdrop isolate overflow-clip bg-card">
        <WhyHomivo />
        <WorkerRecruitment />
      </div>
      <LandingFinalCta />
    </div>
  );
}
