import { redirect } from "next/navigation";

export default async function JoinShopPage({
  params,
}: {
  params: Promise<{ code: string }>;
}) {
  const { code } = await params;
  const clean = encodeURIComponent(code.trim().toUpperCase() || "NERZO");
  redirect(`/?shop=${clean}`);
}
