"use client";

import React from "react";
import {
  LayoutDashboard,
  Briefcase,
  Users,
  ShoppingCart,
  Package,
  Boxes,
  Wallet,
  CalendarClock,
  CreditCard,
  MessageSquare,
  BellRing,
  MessageCircle,
  Settings,
  FileText,
  Building2,
  Shield,
  BookmarkCheck,
  KeyRound,
} from "lucide-react";
import type { NavIconName } from "@/lib/navigation";

const ICON_MAP: Record<NavIconName, React.ComponentType<{ className?: string }>> = {
  LayoutDashboard,
  Briefcase,
  Users,
  ShoppingCart,
  BookmarkCheck,
  Package,
  Boxes,
  Wallet,
  CalendarClock,
  CreditCard,
  MessageSquare,
  BellRing,
  MessageCircle,
  Settings,
  FileText,
  Building2,
  Shield,
  KeyRound,
};

export function NavIcon({
  name,
  className = "h-4 w-4",
}: {
  name?: NavIconName;
  className?: string;
}) {
  if (!name) return null;
  const Icon = ICON_MAP[name];
  if (!Icon) return null;
  return <Icon className={className} />;
}
