"use client";

export default function ErrorPage({
  reset,
}: {
  error: Error & { digest?: string };
  reset: () => void;
}) {
  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-nerzo-canvas px-4 text-center">
      <div className="rounded-3xl border border-nerzo-stroke bg-white p-10 shadow-card">
        <h1 className="text-2xl font-extrabold text-nerzo-deep">
          Something went wrong
        </h1>
        <p className="mt-2 text-sm text-nerzo-muted">
          Please try reloading this screen.
        </p>
        <button
          onClick={reset}
          className="mt-6 rounded-xl bg-nerzo-deep px-5 py-2.5 text-sm font-extrabold text-white"
        >
          Try again
        </button>
      </div>
    </div>
  );
}
