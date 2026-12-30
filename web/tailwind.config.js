/** @type {import('tailwindcss').Config} */
module.exports = {
  content: [
    "./app/**/*.{js,ts,jsx,tsx,mdx}",
    "./components/**/*.{js,ts,jsx,tsx,mdx}",
  ],
  theme: {
    extend: {
      fontFamily: {
        sans: ["var(--font-jakarta)", "system-ui", "sans-serif"],
      },
      colors: {
        nerzo: {
          deep: "#1F06AC",
          royal: "#0F42C0",
          sky: "#5882E8",
          volt: "#E3EF4F",
          canvas: "#F5F7FC",
          stroke: "#E1E6F2",
          soft: "#EBF0FD",
          ink: "#131836",
          muted: "#4E5878",
          subtle: "#8C96B2",
        },
      },
      boxShadow: {
        card: "0 6px 24px rgba(19, 24, 54, 0.06)",
        float: "0 12px 32px rgba(31, 6, 172, 0.28)",
      },
    },
  },
  plugins: [],
};
