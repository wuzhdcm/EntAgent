import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import path from "path";
const backendTarget = process.env.RAGENT_BACKEND_URL ?? "http://localhost:9090";
console.info(`Vite backend target: ${JSON.stringify(backendTarget)}`);
export default defineConfig({
    plugins: [react()],
    resolve: {
        alias: {
            "@": path.resolve(__dirname, "./src")
        }
    },
    server: {
        port: 5173,
        proxy: {
            "/api": {
                target: backendTarget,
                changeOrigin: true,
                secure: false
            }
        }
    }
});
