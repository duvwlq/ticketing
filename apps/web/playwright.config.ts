import { defineConfig } from "@playwright/test";

const apiOrigin = "http://127.0.0.1:8095";
const webOrigin = "http://127.0.0.1:3600";
const windows = process.platform === "win32";
const backendCommand = windows
  ? "..\\..\\gradlew.bat -p ..\\.. :apps:api:bootRun --args=\"--server.port=8095 --spring.profiles.active=db,demo,identity-harness --spring.flyway.locations=classpath:db/migration,filesystem:src/test/resources/db/testdata --ticketing.reservation-hold-duration=PT10S\""
  : "sh ../../gradlew -p ../.. :apps:api:bootRun --args=\"--server.port=8095 --spring.profiles.active=db,demo,identity-harness --spring.flyway.locations=classpath:db/migration,filesystem:src/test/resources/db/testdata --ticketing.reservation-hold-duration=PT10S\"";
const frontendCommand = windows
  ? `cmd /c "set TICKETING_API_ORIGIN=${apiOrigin}&& set NEXT_DIST_DIR=.next-e2e&& npm run build&& next start --hostname 127.0.0.1 --port 3600"`
  : `TICKETING_API_ORIGIN=${apiOrigin} NEXT_DIST_DIR=.next-e2e npm run build && NEXT_DIST_DIR=.next-e2e next start --hostname 127.0.0.1 --port 3600`;

export default defineConfig({
  testDir: "./e2e",
  timeout: 90_000,
  expect: { timeout: 10_000 },
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [["list"], ["html", { open: "never" }]],
  outputDir: "test-results",
  use: {
    baseURL: webOrigin,
    actionTimeout: 15_000,
    navigationTimeout: 15_000,
    browserName: "chromium",
    channel: process.env.CI ? undefined : "chrome",
    screenshot: "only-on-failure",
    // Network traces can persist Authorization headers, so this credential harness does not retain them.
    trace: "off",
    video: "retain-on-failure",
  },
  webServer: [
    {
      command: backendCommand,
      url: `${apiOrigin}/actuator/health/readiness`,
      timeout: 120_000,
      reuseExistingServer: false,
    },
    {
      command: frontendCommand,
      url: webOrigin,
      timeout: 120_000,
      reuseExistingServer: false,
    },
  ],
});
