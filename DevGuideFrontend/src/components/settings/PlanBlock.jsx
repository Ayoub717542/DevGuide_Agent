import { useState } from "react";
import { BorderBeam } from "border-beam";
import { toast } from "sonner";
import { getMe } from "../../api/Client";
import { cancelSubscription } from "../../api/paddle";
import { useAuth } from "../../context/AuthContext";
import UpgradeDialog from "../chat/UpgradeDialog";
import { Button } from "../ui/button";
import { ConfirmDialog } from "../ui/confirm-dialog";
import { Block, Row } from "./Block";

const REFRESH_DELAY_MS = 4000;

function formatDate(value) {
  return new Date(value).toLocaleDateString([], { day: "numeric", month: "short", year: "numeric" });
}

function proText(endDate, requested) {
  if (endDate) return `Pro until ${endDate}. Then you go back to the free plan.`;
  if (requested) return "Cancel requested. Pro stays until the end of the month you paid for.";
  return "30 messages a day, unlimited PDFs, Trello and unlimited GitHub for your repos";
}

function Help({ children }) {
  return <p className="mt-0.5 text-[0.8125rem] lg:text-sm text-muted-foreground">{children}</p>;
}

export default function PlanBlock() {
  const { user, setUser } = useAuth();
  const [upgrade, setUpgrade] = useState(null);
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);
  const [requested, setRequested] = useState(false);

  if (user.role === "ADMIN") return null;

  const cancel = async () => {
    setBusy(true);
    try {
      await cancelSubscription();
      setRequested(true);
      toast.success("Subscription canceled", { description: "Pro stays until the end of the month you paid for" });
      setTimeout(() => getMe().then(setUser).catch(() => {}), REFRESH_DELAY_MS);
    } catch (e) {
      toast.error(e.response?.data?.message || "Could not cancel the subscription. Try again.");
    } finally {
      setBusy(false);
    }
  };

  if (!user.pro) {
    return (
      <Block title="Plan" lead="What your tutor can do for you each day">
        <Row title="Free plan" help={<Help>20 messages, 1 PDF and 2 GitHub messages about your repos a day</Help>}>
          <BorderBeam size="sm" colorVariant="ocean" theme="dark">
            <Button variant="outline" onClick={() => setUpgrade("plan")}>Get Pro</Button>
          </BorderBeam>
        </Row>
        <UpgradeDialog reason={upgrade} onClose={() => setUpgrade(null)} />
      </Block>
    );
  }

  const endDate = user.cancelEffectiveAt ? formatDate(user.cancelEffectiveAt) : null;

  return (
    <Block title="Plan" lead="What your tutor can do for you each day">
      <Row
        title="DevGuide Pro"
        help={<Help>{proText(endDate, requested)}</Help>}
      >
        {!endDate && !requested && (
          <Button variant="outline" disabled={busy} onClick={() => setConfirming(true)}>
            Cancel subscription
          </Button>
        )}
      </Row>

      <ConfirmDialog
        open={confirming}
        onOpenChange={setConfirming}
        title="Cancel DevGuide Pro?"
        description="You keep Pro until the end of the month you paid for. Then you go back to the free plan."
        confirmLabel="Cancel subscription"
        danger={false}
        onConfirm={cancel}
      />
    </Block>
  );
}
