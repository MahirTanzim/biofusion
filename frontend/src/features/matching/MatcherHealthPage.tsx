import { useEffect, useState } from "react";
import { request } from "../../shared/http";

type Health = {
  modality: string;
  engine: string;
  modelVersion: string;
  available: boolean;
  simulated: boolean;
};

export default function MatcherHealthPage() {
  const [matchers, setMatchers] = useState<Health[]>([]);
  const [message, setMessage] = useState("");
  useEffect(() => {
    request<Health[]>("/api/v1/matchers/health")
      .then(setMatchers).catch((e) => setMessage(e.message));
  }, []);
  return (
    <section>
      <h2>Matcher health</h2>
      <p role="status">{message}</p>
      <ul>{matchers.map((m) =>
        <li key={m.modality}>
          {m.modality}: {m.engine} {m.modelVersion} ·
          {m.available ? " available" : " unavailable"} ·
          simulated: {String(m.simulated)}
        </li>)}</ul>
    </section>
  );
}
