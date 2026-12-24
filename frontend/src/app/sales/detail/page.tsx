"use client";

import { Suspense, useEffect } from "react";
import { useRouter, useSearchParams } from "next/navigation";

function RedirectContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  useEffect(() => {
    const id = searchParams.get("id");
    router.replace(id ? `/reservations/detail?id=${encodeURIComponent(id)}` : "/reservations?view=salles");
  }, [router, searchParams]);
  return null;
}

export default function SaleDetailRedirectPage() {
  return (
    <Suspense fallback={null}>
      <RedirectContent />
    </Suspense>
  );
}
