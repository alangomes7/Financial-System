"use client";

import { useEffect } from "react";
import { useRouter } from "next/navigation";

export default function SalesRedirectPage() {
  const router = useRouter();
  useEffect(() => {
    router.replace("/reservations?view=salles");
  }, [router]);
  return null;
}
