import { createRoot } from "react-dom/client";
import "../src/index.css";
import { ProBadge, UserAvatar } from "../src/components/ui/user-avatar";

function SidebarRow({ name, email, pro }) {
  return (
    <div className="flex w-64 items-center gap-2.5 border-t bg-secondary px-3 py-3">
      <UserAvatar name={name} pro={pro} className="size-8 text-[0.8125rem] font-semibold" />
      <div className="min-w-0 text-sm">
        <div className="flex items-center gap-1.5">
          <span className="truncate font-medium">{name}</span>
          {pro && <ProBadge className="shrink-0" />}
        </div>
        <div className="truncate text-xs text-muted-foreground">{email}</div>
      </div>
    </div>
  );
}

function SettingsHeader({ name, email, pro }) {
  return (
    <div className="flex items-center gap-4">
      <UserAvatar name={name} pro={pro} border className="size-14 text-xl font-medium" />
      <div className="min-w-0">
        <div className="flex items-center gap-2">
          <b className="truncate text-base font-medium lg:text-lg">{name}</b>
          {pro && <ProBadge className="shrink-0" />}
        </div>
        <span className="text-sm text-muted-foreground">{email}</span>
      </div>
    </div>
  );
}

createRoot(document.getElementById("root")).render(
  <div className="flex flex-col gap-6 p-6">
    <SidebarRow name="Ayoub Hadi" email="free@test.com" />
    <SidebarRow name="Ayoub Hadi" email="pro@test.com" pro />
    <SettingsHeader name="Ayoub Hadi" email="free@test.com" />
    <SettingsHeader name="Ayoub Hadi" email="pro@test.com" pro />
  </div>
);
