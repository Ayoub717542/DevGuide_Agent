import { cn } from "cn";

export function UserAvatar({ name, pro, border, className }) {
  const letter = (name || "?")[0].toUpperCase();

  if (!pro) {
    return (
      <div className={cn("grid shrink-0 place-items-center rounded-full bg-card", className, border && "border")}>
        {letter}
      </div>
    );
  }

  return (
    <div className={cn("pro-ring grid shrink-0 place-items-center rounded-full p-0.5", className)} title="DevGuide Pro">
      <div className="grid size-full place-items-center rounded-full bg-card">{letter}</div>
    </div>
  );
}

export function ProBadge({ className }) {
  return (
    <span
      className={cn(
        "inline-flex items-center rounded-md border border-success/40 px-1.5 text-[0.6875rem] leading-[1.125rem] font-medium text-success",
        className
      )}
    >
      Pro
    </span>
  );
}
