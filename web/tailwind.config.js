/** @type {import('tailwindcss').Config} */
export default {
  darkMode: "class",
  content: ["./index.html", "./src/**/*.{js,ts,jsx,tsx}"],
  theme: {
    extend: {
      colors: {
        emeraldBrand: {
          DEFAULT: "#096E5E",
          light: "#43CFAF",
          dark: "#075347",
          container: "#D4F2EA",
          bubbleLight: "#D9F5EC",
          bubbleDark: "#14473B",
        },
      },
      fontFamily: {
        cairo: ["'Cairo'", "sans-serif"],
        jakarta: ["'Plus Jakarta Sans'", "sans-serif"],
      },
    },
  },
  plugins: [],
};
