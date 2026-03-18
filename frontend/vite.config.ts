import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      "/events": "http://localhost:8008",
      "/schedules": "http://localhost:8008",
      "/reservations": "http://localhost:8008"
    }
  }
});
