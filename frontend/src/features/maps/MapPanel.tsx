import { Component, lazy, Suspense, type ComponentProps, type ReactNode } from 'react';

const ServiceMap = lazy(() =>
  import('./ServiceMap').then((module) => ({ default: module.ServiceMap })),
);

class MapBoundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false };

  static getDerivedStateFromError() {
    return { failed: true };
  }

  render() {
    return this.state.failed ? (
      <p role="status" className="text-sm text-muted-foreground">
        Không mở được bản đồ. Hãy kiểm tra kết nối rồi tải lại trang.
      </p>
    ) : (
      this.props.children
    );
  }
}

export function MapPanel(props: ComponentProps<typeof ServiceMap>) {
  return (
    <MapBoundary>
      <Suspense fallback={<p role="status">Đang mở bản đồ…</p>}>
        <ServiceMap {...props} />
      </Suspense>
    </MapBoundary>
  );
}
