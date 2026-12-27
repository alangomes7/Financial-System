"use client";

import React, { useEffect, useState } from "react";
import { User } from "lucide-react";
import { customersApi } from "@/lib/api";

const avatarCache = new Map<string, string>();
const inFlightRequests = new Map<string, Promise<string | null>>();

export function invalidateCustomerAvatarCache(customerId: string): void {
  const prefix = `${customerId}:`;
  for (const [key, url] of avatarCache.entries()) {
    if (key.startsWith(prefix)) {
      URL.revokeObjectURL(url);
      avatarCache.delete(key);
    }
  }
}

function getInitials(name: string): string {
  const parts = name
    .trim()
    .split(/\s+/)
    .filter(Boolean);
  if (parts.length === 0) return "";
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

const SIZE_CLASSES: Record<"sm" | "md" | "lg" | "xl", string> = {
  sm: "h-8 w-8 text-xs",
  md: "h-10 w-10 text-xs",
  lg: "h-14 w-14 text-base",
  xl: "h-16 w-16 text-lg",
};

const ICON_SIZES: Record<"sm" | "md" | "lg" | "xl", string> = {
  sm: "h-4 w-4",
  md: "h-5 w-5",
  lg: "h-6 w-6",
  xl: "h-7 w-7",
};

export function CustomerAvatar({
  customerId,
  name,
  photo,
  updatedAt,
  size = "md",
  className = "",
}: {
  customerId: string;
  name: string;
  photo?: string | null;
  updatedAt?: string;
  size?: "sm" | "md" | "lg" | "xl";
  className?: string;
}) {
  const isProtectedPhoto = Boolean(photo && photo.startsWith("/api/"));
  const cacheKey = `${customerId}:${photo || ""}:${updatedAt || ""}`;
  const [fetchedEntry, setFetchedEntry] = useState<{
    key: string;
    url: string | null;
  } | null>(null);
  const [failedKey, setFailedKey] = useState<string | null>(null);

  const cachedUrl = isProtectedPhoto ? avatarCache.get(cacheKey) ?? null : null;
  const asyncUrl = fetchedEntry?.key === cacheKey ? fetchedEntry.url : null;
  const rawSrc = !photo ? null : !isProtectedPhoto ? photo : cachedUrl ?? asyncUrl;
  const src = failedKey === cacheKey ? null : rawSrc;

  useEffect(() => {
    if (!photo || !isProtectedPhoto) {
      return;
    }

    if (avatarCache.has(cacheKey)) {
      return;
    }

    let cancelled = false;
    let pending = inFlightRequests.get(cacheKey);
    if (!pending) {
      pending = customersApi
        .fetchPhotoBlob(customerId)
        .then((res) => {
          const objectUrl = URL.createObjectURL(res.blob);
          avatarCache.set(cacheKey, objectUrl);
          return objectUrl;
        })
        .catch(() => null)
        .finally(() => {
          inFlightRequests.delete(cacheKey);
        });
      inFlightRequests.set(cacheKey, pending);
    }

    void pending.then((resolvedUrl) => {
      if (!cancelled) {
        setFetchedEntry({ key: cacheKey, url: resolvedUrl });
      }
    });

    return () => {
      cancelled = true;
    };
  }, [cacheKey, customerId, isProtectedPhoto, photo]);

  const initials = getInitials(name);

  if (src) {
    return (
      /* eslint-disable-next-line @next/next/no-img-element */
      <img
        src={src}
        alt={name}
        onError={() => setFailedKey(cacheKey)}
        className={`shrink-0 rounded-full border border-slate-200 object-cover bg-slate-100 ${SIZE_CLASSES[size]} ${className}`}
      />
    );
  }

  return (
    <div
      aria-label={name}
      className={`flex shrink-0 items-center justify-center rounded-full border border-indigo-100 bg-indigo-50 font-semibold text-indigo-700 ${SIZE_CLASSES[size]} ${className}`}
    >
      {initials || <User className={ICON_SIZES[size]} />}
    </div>
  );
}
