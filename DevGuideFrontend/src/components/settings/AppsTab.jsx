import { useEffect, useEffectEvent, useRef, useState } from "react";
import { BorderBeam } from "border-beam";
import { toast } from "sonner";
import { API_URL } from "../../api/axiosApi";
import { getMe } from "../../api/Client";
import { disconnectTrello, finishConnect, getConnectUrl } from "../../api/trello";
import { disconnectGithub, startGithubConnect } from "../../api/user";
import { useAuth } from "../../context/AuthContext";
import UpgradeDialog from "../chat/UpgradeDialog";
import { Button } from "../ui/button";
import AppRow from "./AppRow";

const trelloReturn = () => new URLSearchParams(window.location.hash.slice(1));

function githubText(user) {
  if (!user.pro) return "Free: 2 messages a day about your own repos. Public repos are unlimited.";
  if (user.githubConnected) return "Your tutor can read your repositories when you ask";
  return "Connect your GitHub account. It can use a different email than this account.";
}

function trelloText(user) {
  if (!user.pro && user.trelloConnected) return "Connected. Works again with Pro.";
  if (!user.pro) return "Your tutor creates cards and checklists when you ask";
  if (user.trelloConnected) return "Your tutor can create cards and checklists when you ask";
  return "You need a Trello workspace. New to Trello? Create one at trello.com first.";
}

export default function AppsTab() {
  const { user, setUser } = useAuth();
  const [busy, setBusy] = useState(false);
  const [upgrade, setUpgrade] = useState(null);
  const finishedRef = useRef(false);

  const refreshUser = async () => setUser(await getMe());

  const finishTrello = useEffectEvent(() => {
    const params = trelloReturn();
    const code = params.get("trello_code");
    const state = params.get("trello_state");
    if (finishedRef.current || (!code && !params.get("trello"))) return;
    finishedRef.current = true;
    window.history.replaceState(null, "", "/settings");
    if (!code) {
      if (params.get("trello") === "error") toast.error("Trello connection failed", { description: "Try again" });
      return;
    }

    const request = finishConnect(code, state).then((result) => {
      if (!result.connected) throw new Error("not connected");
      return refreshUser();
    });
    toast.promise(request, {
      loading: "Connecting Trello…",
      success: "Trello connected",
      error: "Trello connection failed",
    });
  });

  useEffect(() => finishTrello(), []);

  const connectTrello = async () => {
    setBusy(true);
    try {
      const { url } = await getConnectUrl();
      window.location.href = url;
    } catch {
      toast.error("Could not open Trello", { description: "Try again" });
      setBusy(false);
    }
  };

  const connectGithub = async () => {
    setBusy(true);
    try {
      await startGithubConnect();
      sessionStorage.setItem("connectingGithub", "1");
      window.location.href = `${API_URL}/oauth2/authorization/github`;
    } catch {
      toast.error("Could not open GitHub", { description: "Try again" });
      setBusy(false);
    }
  };

  const disconnect = async (action, name) => {
    setBusy(true);
    const request = action().then(refreshUser);
    toast.promise(request, {
      loading: `Disconnecting ${name}…`,
      success: `${name} disconnected`,
      error: `Could not disconnect ${name}`,
    });
    try {
      await request;
    } catch {
      return;
    } finally {
      setBusy(false);
    }
  };

  return (
    <div>
      <h2 className="text-[0.9375rem] font-medium lg:text-lg">Connected apps</h2>
      <p className="mt-0.5 mb-4 max-w-[62ch] text-sm text-muted-foreground lg:text-[0.9375rem]">
        Your tutor uses these only when you ask about them.
      </p>

      <div className="rounded-xl border bg-secondary">
        <AppRow
          logo="/github.svg"
          name="GitHub"
          connected={user.githubConnected}
          text={githubText(user)}
        >
          {user.githubConnected ? (
            <Button variant="outline" disabled={busy} onClick={() => disconnect(disconnectGithub, "GitHub")}>
              Disconnect
            </Button>
          ) : (
            <Button variant="outline" disabled={busy} onClick={connectGithub}>
              Connect
            </Button>
          )}
        </AppRow>

        <AppRow
          logo="/trello.svg"
          name="Trello"
          connected={user.trelloConnected}
          locked={!user.pro}
          text={trelloText(user)}
        >
          {user.trelloConnected ? (
            <Button variant="outline" disabled={busy} onClick={() => disconnect(disconnectTrello, "Trello")}>
              Disconnect
            </Button>
          ) : !user.pro ? (
            <BorderBeam size="sm" colorVariant="ocean" theme="dark">
              <Button variant="outline" onClick={() => setUpgrade("pro")}>
                Get Pro
              </Button>
            </BorderBeam>
          ) : (
            <Button variant="outline" disabled={busy} onClick={connectTrello}>
              Connect
            </Button>
          )}
        </AppRow>
      </div>

      <p className="mt-4 rounded-xl border bg-secondary px-4 py-3 text-[0.8125rem] lg:text-sm text-muted-foreground">
        Your tutor never changes your Trello board on its own. Each change waits in the chat until you approve it.
      </p>

      <UpgradeDialog reason={upgrade} onClose={() => setUpgrade(null)} />
    </div>
  );
}
