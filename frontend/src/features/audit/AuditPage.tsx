import { useEffect, useState } from "react";
import { request } from "../../shared/http";

type Event = {
  seq: number;
  occurredAt: string;
  actorId: string | null;
  action: string;
  targetId: string | null;
  result: string;
};

export default function AuditPage() {
  const [events, setEvents] = useState<Event[]>([]);
  const [message, setMessage] = useState("");
  useEffect(() => {
    request<Event[]>("/api/v1/audit-events")
      .then(setEvents).catch((e) => setMessage(e.message));
  }, []);
  return (
    <section>
      <h2>Audit events</h2>
      <p role="status">{message}</p>
      <ul>{events.map((e) =>
        <li key={e.seq}>{e.occurredAt} · {e.action} · {e.result}</li>)}</ul>
    </section>
  );
}
