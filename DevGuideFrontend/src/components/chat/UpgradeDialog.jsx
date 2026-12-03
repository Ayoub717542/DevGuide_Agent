import { Dialog } from "@base-ui/react/dialog";
import { ArrowRight, Code, FileText, Lock, MessageSquare, RotateCcw, SquareKanban, X } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";
import { getMe } from "../../api/Client";
import { openCheckout } from "../../api/paddle";
import { useAuth } from "../../context/AuthContext";

const PRO_MESSAGES_PER_DAY = 30;

const REASONS = {
  messages: {
    text: "You used all your free messages for today. Pro gives you more room to practice.",
    usage: (reset) => `All free messages used · resets at ${reset}`,
  },
  pdf: {
    text: "The free plan includes 1 PDF a day. Pro lets you upload as many as you need.",
    usage: (reset) => `1 / 1 PDF today · resets at ${reset}`,
  },
  github: {
    text: "You used your 2 free GitHub messages about your repos today. Public repos still work. Pro makes it unlimited.",
    usage: (reset) => `2 / 2 GitHub messages today · resets at ${reset}`,
  },
  plan: {
    text: "Get more room to practice, Trello in your chat and unlimited GitHub for your repos.",
    usage: () => "You're on the free plan",
  },
  pro: {
    text: "Trello works inside your chat with Pro. Plan your cards and checklists while you learn.",
    usage: () => "Included with Pro",
  },
};

function GithubIcon() {
  return (
    <span
      aria-hidden="true"
      className="size-[1.125rem] shrink-0 bg-current"
      style={{ mask: "url(/github.svg) center / contain no-repeat", WebkitMask: "url(/github.svg) center / contain no-repeat" }}
    />
  );
}

const FEATURES = [
  { icon: <MessageSquare />, label: `${PRO_MESSAGES_PER_DAY} messages a day` },
  { icon: <FileText />, label: "Unlimited PDF uploads" },
  { icon: <GithubIcon />, label: "Unlimited GitHub for your repos" },
  { icon: <SquareKanban />, label: "Trello boards and cards" },
  { icon: <Code />, label: "More quizzes and challenges" },
  { icon: <RotateCcw />, label: "Cancel anytime" },
];

function resetTime() {
  const now = new Date();
  const nextUtcMidnight = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate() + 1));
  return nextUtcMidnight.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
}

const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

async function waitForPro(setUser) {
  for (let attempt = 0; attempt < 10; attempt++) {
    await wait(2000);
    const me = await getMe().catch(() => null);
    if (me?.pro) {
      setUser(me);
      toast.success("Welcome to DevGuide Pro");
      return;
    }
  }
  toast("Payment received. Pro will be active in a moment, try refreshing the page.");
}

function Logo() {
  return (
    <div className="mx-auto mb-5 grid size-20 place-items-center rounded-[1.25rem] border border-white/15 bg-gradient-to-b from-[#161B22] to-[#0E1117] shadow-[0_0.75rem_1.75rem_rgb(0_0_0/0.55)] max-sm:mb-4 max-sm:size-16 [@media(max-height:32rem)]:hidden">
      <svg viewBox="26 28 76 74" aria-hidden="true" className="size-13 max-sm:size-10.5">
        <path d="M42 28H86a16 16 0 0 1 16 16V70a16 16 0 0 1-16 16H60L40 102V86a16 16 0 0 1-14-16V44a16 16 0 0 1 16-16Z" fill="#FFFFFF" />
        <path d="M46 44 60 57 46 70" fill="none" stroke="#0E1117" strokeWidth="8" strokeLinecap="round" strokeLinejoin="round" />
        <path d="M68 70H84" fill="none" stroke="#3FB950" strokeWidth="8" strokeLinecap="round" />
      </svg>
    </div>
  );
}

export default function UpgradeDialog({ reason, onClose }) {
  const content = REASONS[reason] ?? REASONS.messages;

  const { setUser } = useAuth();
  const [opening, setOpening] = useState(false);

  const checkout = async () => {
    setOpening(true);
    try {
      await openCheckout(() => waitForPro(setUser));
      onClose();
    } catch (e) {
      toast.error(e.response?.data?.message || e.message || "Could not open the checkout.");
    } finally {
      setOpening(false);
    }
  };

  return (
    <Dialog.Root open={Boolean(reason)} onOpenChange={(open) => !open && onClose()}>
      <Dialog.Portal>
        <Dialog.Backdrop className="fixed inset-0 z-50 bg-black/70 transition-opacity duration-200 data-[ending-style]:opacity-0 data-[starting-style]:opacity-0" />
        <Dialog.Viewport className="fixed inset-0 z-50 flex items-end justify-center overflow-y-auto sm:items-center sm:p-4 [@media(max-height:32rem)]:items-start [@media(max-height:32rem)]:p-4">
          <Dialog.Popup className="relative w-full border bg-card px-5 pt-7 pb-[calc(1.25rem+env(safe-area-inset-bottom))] shadow-2xl transition-[transform,opacity] duration-200 ease-[cubic-bezier(0.2,0,0,1)] data-[ending-style]:translate-y-2 data-[ending-style]:opacity-0 data-[starting-style]:translate-y-2 data-[starting-style]:opacity-0 max-sm:rounded-t-2xl sm:max-w-[31rem] sm:rounded-2xl sm:px-6 sm:pt-8 sm:pb-6 [@media(max-height:32rem)]:rounded-2xl">
            <Dialog.Close
              aria-label="Close"
              className="absolute top-3 right-3 grid size-8 place-items-center rounded-lg text-muted-foreground transition-colors hover:bg-muted hover:text-foreground focus-visible:outline-2 focus-visible:outline-link"
            >
              <X className="size-4" />
            </Dialog.Close>

            <Logo />

            <Dialog.Title className="text-center text-[1.3125rem] leading-tight font-semibold sm:text-2xl">
              Upgrade to DevGuide <span className="text-success">Pro</span>
            </Dialog.Title>
            <Dialog.Description className="mt-2 text-center text-[0.9375rem] leading-normal text-muted-foreground">
              {content.text}
            </Dialog.Description>

            <p className="mx-auto mt-4 flex w-fit max-w-full items-center gap-2 rounded-lg border bg-secondary px-2.5 py-1.5 font-mono text-[0.6875rem] text-muted-foreground sm:text-xs">
              <span className="size-1.5 shrink-0 rounded-full bg-warning" />
              {content.usage(resetTime())}
            </p>

            <ul className="my-5 grid gap-2.5 sm:my-6 sm:grid-cols-2 sm:gap-x-4 sm:gap-y-3 [@media(max-height:32rem)]:grid-cols-2">
              {FEATURES.map(({ icon, label }) => (
                <li key={label} className="flex items-center gap-2.5 text-sm [&_svg]:size-[1.125rem] [&_svg]:shrink-0 [&>svg]:text-muted-foreground [&>span]:text-muted-foreground">
                  {icon}
                  {label}
                </li>
              ))}
            </ul>

            <div className="flex h-13 items-center gap-3 rounded-xl border border-success/55 bg-popover px-4">
              <span className="grid size-4 place-items-center rounded-full border border-success">
                <span className="size-2 rounded-full bg-success" />
              </span>
              <span className="text-sm font-medium">Monthly</span>
              <span className="ml-auto text-sm tabular-nums">
                $19 <span className="text-muted-foreground">/ month</span>
              </span>
            </div>

            <div className="upgrade-glow mt-4 rounded-[0.625rem]">
              <button
                type="button"
                onClick={checkout}
                disabled={opening}
                className="disabled:cursor-wait disabled:opacity-80 flex h-11 w-full items-center justify-center gap-2 rounded-[0.625rem] bg-white text-[0.9375rem] font-medium text-[#0E1117] transition-[background-color,transform] duration-150 hover:bg-[#E6EDF3] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-link active:scale-[0.99]"
              >
                {opening ? "Opening checkout…" : "Continue to checkout · $19"}
                {!opening && <ArrowRight className="size-4" />}
              </button>
            </div>

            <div className="mt-3 flex items-center justify-between gap-4 text-[0.8125rem] text-muted-foreground">
              <Dialog.Close className="rounded py-1 transition-colors hover:text-foreground focus-visible:outline-2 focus-visible:outline-link">
                Not now
              </Dialog.Close>
              <span className="flex items-center gap-1.5">
                <Lock className="size-3.5" />
                Secure payment with Paddle
              </span>
            </div>
          </Dialog.Popup>
        </Dialog.Viewport>
      </Dialog.Portal>
    </Dialog.Root>
  );
}
