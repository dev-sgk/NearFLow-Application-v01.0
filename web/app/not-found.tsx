import Link from "next/link";

export default function NotFound() {
  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-nerzo-canvas px-4 text-center">
      <div className="rounded-3xl border border-nerzo-stroke bg-white p-10 shadow-card">
        <h1 className="text-4xl font-extrabold text-nerzo-deep">404</h1>
        <p className="mt-2 text-sm text-nerzo-muted">
          This page could not be found.
        </p>
        <Link
          href="/"
          className="mt-6 inline-block rounded-xl bg-nerzo-deep px-5 py-2.5 text-sm font-extrabold text-white"
        >
          Back to Nerzo
        </Link>
      </div>
    </div>
  );
}
