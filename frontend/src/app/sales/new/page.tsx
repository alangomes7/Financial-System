"use client";

import { Suspense, useEffect } from "react";
import { useRouter, useSearchParams } from "next/navigation";

function RedirectContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  useEffect(() => {
    const customerId = searchParams.get("customerId");
    router.replace(
      customerId
        ? `/reservations?new=1&mode=salle&customerId=${encodeURIComponent(customerId)}`
        : "/reservations?new=1&mode=salle"
    );
  }, [router, searchParams]);
  return null;
}

export default function NewSaleRedirectPage() {
  return (
    <Suspense fallback={null}>
      <RedirectContent />
    </Suspense>
  );
}
