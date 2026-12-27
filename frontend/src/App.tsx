import { useEffect, useState } from "react";

type Status = { backend: boolean; faceMatcher: boolean };

export default function App() {
  const [status, setStatus] = useState<Status | null>(null);
  const [error, setError] = useState(false);

  useEffect(() => {
    fetch("/api/v1/system/status")
      .then((r) => (r.ok ? r.json() : Promise.reject()))
      .then(setStatus)
      .catch(() => setError(true));
  }, []);

  if (error) return <p>Backend unreachable</p>;
  if (!status) return <p>Checking…</p>;
  return (
    <main>
      <h1>BioFusion</h1>
      <p>Backend: up</p>
      <p>Face matcher: {status.faceMatcher ? "up" : "down"}</p>
    </main>
  );
}