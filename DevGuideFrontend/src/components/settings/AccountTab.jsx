import { useAuth } from "../../context/AuthContext";
import { ProBadge, UserAvatar } from "../ui/user-avatar";
import { Block } from "./Block";
import DeleteAccount from "./DeleteAccount";
import EmailRow from "./EmailRow";
import NameRow from "./NameRow";
import PasswordBlock from "./PasswordBlock";
import PlanBlock from "./PlanBlock";

export default function AccountTab() {
  const { user } = useAuth();
  const name = user.name || user.email;

  return (
    <>
      <div className="mb-6 flex items-center gap-4">
        <UserAvatar name={name} pro={user.pro} border className="size-14 text-xl font-medium" />
        <div className="min-w-0">
          <div className="flex items-center gap-2">
            <b className="truncate text-base font-medium lg:text-lg">{name}</b>
            {user.pro && <ProBadge className="shrink-0" />}
          </div>
          <span className="text-sm text-muted-foreground lg:text-[0.9375rem]">{user.email}</span>
        </div>
      </div>

      <Block title="Profile" lead="Your tutor uses your name when it talks to you">
        <NameRow />
        <EmailRow />
      </Block>

      <PlanBlock />
      <PasswordBlock />
      <DeleteAccount />
    </>
  );
}
