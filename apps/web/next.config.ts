import type { NextConfig } from "next";

const config: NextConfig = {
  async rewrites() {
    const target = process.env.APP_INTERNAL_API_URL ?? "http://127.0.0.1:8080";
    return [{ source: "/api/v1/:path*", destination: target + "/api/v1/:path*" }];
  },
  async headers() {
    return [{
      source: "/:path*",
      headers: [
        { key: "Referrer-Policy", value: "no-referrer" },
        { key: "X-Content-Type-Options", value: "nosniff" },
        { key: "X-Frame-Options", value: "DENY" },
      ],
    }];
  },
};

export default config;
