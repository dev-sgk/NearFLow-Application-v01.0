export function NerzoLogo({ size = 40 }: { size?: number }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 100 100"
      aria-label="Nerzo Logo"
      className="shrink-0"
    >
      <rect width="100" height="100" rx="24" fill="#E3EF4F" />
      <path
        d="M31 53 V28 L69 53 V28"
        stroke="#1F06AC"
        strokeWidth="11"
        strokeLinecap="round"
        strokeLinejoin="round"
        fill="none"
      />
      <path
        d="M29 66 C42 79, 58 79, 71 66"
        stroke="#0F42C0"
        strokeWidth="6.5"
        strokeLinecap="round"
        fill="none"
      />
    </svg>
  );
}
