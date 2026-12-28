import { useState, type FormEvent } from "react";
import { request } from "../../shared/http";

type Result = {
  attemptId: string;
  outcome: string;
  reasonCodes: string[];
  retryable: boolean;
  simulated: boolean;
  calibrated: boolean;
  policyVersion: number;
};

export default function VerificationPage() {
  const [personId, setPersonId] = useState("");
  const [mode, setMode] = useState("FACE");
  const [result, setResult] = useState<Result | null>(null);
  const [message, setMessage] = useState("");

  async function submit(e: FormEvent) {
    e.preventDefault();
    const form = e.currentTarget as HTMLFormElement;
    const data = new FormData(form);
    const body = new FormData();
    body.set("personId", personId);
    const face = data.get("faceImage");
    const finger = data.get("fingerImage");
    if (face instanceof File && face.size > 0) body.set("faceImage", face);
    if (finger instanceof File && finger.size > 0) body.set("fingerImage", finger);
    if (mode !== "FACE") {
      body.set("fingerPosition", String(data.get("fingerPosition")));
      body.set("dpi", String(data.get("dpi")));
    }
    try {
      const endpoint = mode === "FACE" ? "face"
        : mode === "FINGERPRINT" ? "fingerprint" : "multimodal";
      const value = await request<Result>(`/api/v1/verifications/${endpoint}`, {
        method: "POST",
        headers: { "Idempotency-Key": crypto.randomUUID() },
        body,
      });
      setResult(value);
      setMessage("");
    } catch (err) {
      setMessage((err as Error).message);
    }
  }

  return (
    <section>
      <h2>Verification</h2>
      <input placeholder="Person ID" value={personId}
        onChange={(e) => setPersonId(e.target.value)} />
      <form onSubmit={submit}>
        <select value={mode} onChange={(e) => setMode(e.target.value)}>
          <option>FACE</option>
          <option>FINGERPRINT</option>
          <option>MULTIMODAL</option>
        </select>
        {mode !== "FINGERPRINT" && <input name="faceImage" type="file" required />}
        {mode !== "FACE" && (
          <>
            <input name="fingerImage" type="file" required />
            <input name="fingerPosition" type="number" min="1" max="10"
              placeholder="Finger 1-10" required />
            <input name="dpi" type="number" min="1" placeholder="DPI" required />
          </>
        )}
        <button>Verify</button>
      </form>
      {result && (
        <div>
          <p>Outcome: {result.outcome}</p>
          <p>Reason: {result.reasonCodes.join(", ") || "None"}</p>
          <p>Policy: {result.policyVersion} · calibrated: {String(result.calibrated)}</p>
          <p>Simulated: {String(result.simulated)} · retryable: {String(result.retryable)}</p>
        </div>
      )}
      <p role="status">{message}</p>
    </section>
  );
}
