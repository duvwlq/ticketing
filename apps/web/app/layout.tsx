import type { Metadata } from "next";
import { SiteShell } from "@/components/layout/site-shell";
import { DemoSessionProvider } from "@/lib/session/demo-session";
import "./globals.css";
import "./foundation.css";

export const metadata: Metadata = {
  title: "StageFlow | Ticketing Systems Lab",
  description: "대기열과 좌석 상태 정합성을 관찰하는 티켓팅 시스템 데모",
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="ko">
      <body>
        <DemoSessionProvider>
          <SiteShell>{children}</SiteShell>
        </DemoSessionProvider>
      </body>
    </html>
  );
}
