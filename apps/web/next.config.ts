import type { NextConfig } from "next";

const apiOrigin = process.env.TICKETING_API_ORIGIN ?? "http://localhost:8090";

const nextConfig: NextConfig = {
  distDir: process.env.NEXT_DIST_DIR ?? ".next",
  async rewrites() {
    return [
      {
        source: "/backend/:path*",
        destination: `${apiOrigin}/api/:path*`,
      },
    ];
  },
};

export default nextConfig;
