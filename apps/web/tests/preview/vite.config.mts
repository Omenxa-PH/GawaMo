import { defineConfig } from "vite";

export default defineConfig({
  define: { "process.env": "{}" },
  publicDir: "../../public",
  server: { host: "127.0.0.1", port: 4172, strictPort: true },
});
