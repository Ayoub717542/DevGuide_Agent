import { useEffect, useRef, useState } from "react";
import { ArrowUp, Lightbulb, Paperclip, Terminal, X } from "lucide-react";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";
import FileLabel from "./FileLabel";

const EXAMPLES = [
  "Explain Java streams with an example",
  "Why does my useEffect run twice?",
  "Quiz me on SQL joins",
  "Review my Spring Boot controller",
];

export default function Composer({ busy, onSend, onStop, onUploadPdf }) {
  const [text, setText] = useState("");
  const [focused, setFocused] = useState(false);
  const [example, setExample] = useState(0);
  const [reduceMotion] = useState(() => window.matchMedia("(prefers-reduced-motion: reduce)").matches);
  const showExamples = !text && !focused && !reduceMotion;
  const [file, setFile] = useState(null);
  const [uploading, setUploading] = useState(false);
  const [hintMode, setHintMode] = useState(false);
  const [devMode, setDevMode] = useState(false);
  const inputRef = useRef(null);

  useEffect(() => {
    const input = inputRef.current;
    input.style.height = "auto";
    input.style.height = `${input.scrollHeight}px`;
  }, [text]);

  useEffect(() => {
    if (!showExamples) return;
    const timer = setInterval(() => setExample((current) => (current + 1) % EXAMPLES.length), 3000);
    return () => clearInterval(timer);
  }, [showExamples]);

  const send = async () => {
    const content = text.trim();
    if (!content || busy || uploading) return;
    setText("");
    setFile(null);
    const sent = await onSend({ content, hintMode, devMode, file });
    if (!sent) setText((current) => current || content);
  };

  const attach = async (e) => {
    const picked = e.target.files[0];
    e.target.value = "";
    if (!picked) return;
    setFile(picked);
    if (picked.type !== "application/pdf") return;

    setUploading(true);
    const uploaded = await onUploadPdf(picked);
    setUploading(false);
    if (!uploaded) setFile(null);
  };

  const handleKeyDown = (e) => {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      send();
    }
  };

  return (
    <div className="mx-auto w-full max-w-190 px-4 pt-3 pb-4 sm:px-7 sm:pb-5.5">
      <div className="rounded-[1.75rem] bg-foreground/6 p-2">
        {file && (
          <div className="mb-1.5 px-1 pt-0.5">
            <FileLabel name={uploading ? `Uploading ${file.name}…` : file.name}>
              {!uploading && (
                <button onClick={() => setFile(null)} aria-label="Remove file" className="text-muted-foreground hover:text-foreground">
                  <X className="size-3.5" />
                </button>
              )}
            </FileLabel>
          </div>
        )}
        <div className="rounded-[1.25rem] bg-background p-2 shadow-sm transition-shadow duration-200 focus-within:shadow-lg">
          <div className="relative">
            <textarea
              ref={inputRef}
              rows={2}
              value={text}
              onChange={(e) => setText(e.target.value)}
              onKeyDown={handleKeyDown}
              onFocus={() => setFocused(true)}
              onBlur={() => setFocused(false)}
              placeholder={showExamples ? "" : "Ask about your code, a concept, or your repo…"}
              aria-label="Your question"
              className="block max-h-48 w-full resize-none overflow-y-auto bg-transparent px-2.5 py-2 leading-6 outline-none placeholder:text-muted-foreground"
            />
            {showExamples && (
              <span
                key={example}
                aria-hidden="true"
                className="pointer-events-none absolute inset-x-0 top-0 px-2.5 py-2 leading-6 text-muted-foreground duration-500 animate-in fade-in"
              >
                {EXAMPLES[example]}
              </span>
            )}
          </div>
          <div className="flex items-center gap-1 pt-1">
            {onUploadPdf && (
              <label className="inline-flex h-9 cursor-pointer items-center gap-1.5 rounded-[0.875rem] px-2.5 text-[0.78125rem] text-muted-foreground hover:bg-foreground/5 hover:text-foreground">
                <Paperclip className="size-4" /> <span className="hidden sm:inline">Attach</span>
                <input type="file" accept="image/png,image/jpeg,image/webp,application/pdf" hidden onChange={attach} />
              </label>
            )}
            <Toggle icon={Lightbulb} label="Hint mode" on={hintMode} onClick={() => setHintMode(!hintMode)} />
            <Toggle icon={Terminal} label="Dev mode" on={devMode} onClick={() => setDevMode(!devMode)} />
            {busy ? (
              <Tip label="Stop">
                <button onClick={onStop} aria-label="Stop" className="ml-auto grid size-9 shrink-0 place-items-center rounded-[0.875rem] bg-primary text-primary-foreground transition hover:bg-primary/85 active:scale-95">
                  <span className="relative grid size-6 place-items-center">
                    <span className="absolute inset-0 rounded-full border-2 border-current/20 border-t-current motion-safe:animate-spin" />
                    <span className="size-2 rounded-[0.125rem] bg-current" />
                  </span>
                </button>
              </Tip>
            ) : (
              <Tip label="Send">
                <button onClick={send} disabled={!text.trim() || uploading} aria-label="Send" className="ml-auto grid size-9 shrink-0 place-items-center rounded-[0.875rem] bg-primary text-primary-foreground transition hover:bg-primary/85 active:scale-95 disabled:bg-foreground/7 disabled:text-foreground/35">
                  <ArrowUp className="size-4" />
                </button>
              </Tip>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}

function Toggle({ icon: Icon, label, on, onClick }) {
  return (
    <Tip label={`${label}: ${on ? "on" : "off"}`}>
      <button
        onClick={onClick}
        aria-pressed={on}
        aria-label={label}
        className={`inline-flex h-9 items-center gap-1.5 whitespace-nowrap rounded-[0.875rem] border px-2.5 text-[0.78125rem] ${
          on ? "border-border bg-foreground/5 text-foreground" : "border-transparent text-muted-foreground hover:bg-foreground/5 hover:text-foreground"
        }`}
      >
        {on && <span className="size-1.5 rounded-full bg-success" />}
        <Icon className="size-4" />
        <span className={on ? "duration-200 motion-safe:animate-in motion-safe:fade-in sm:animate-none" : "hidden sm:inline"}>{label}</span>
      </button>
    </Tip>
  );
}

function Tip({ label, children }) {
  return (
    <Tooltip>
      <TooltipTrigger render={children} />
      <TooltipContent>{label}</TooltipContent>
    </Tooltip>
  );
}
