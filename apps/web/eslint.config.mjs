import nextPlugin from "@next/eslint-plugin-next";
import tseslint from "typescript-eslint";

const config = [
  ...tseslint.configs.recommended,
  nextPlugin.configs["core-web-vitals"],
  { ignores: [".next/**", ".next-*/**", "out/**", "build/**", "next-env.d.ts"] },
];

export default config;
