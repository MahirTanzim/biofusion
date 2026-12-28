import { useEffect, useState, type FormEvent } from "react";
import { registerPerson, searchPersons, type Person } from "./api";

export default function PersonPage({ canWrite }: { canWrite: boolean }) {
  const [people, setPeople] = useState<Person[]>([]);
  const [query, setQuery] = useState("");
  const [ref, setRef] = useState("");
  const [name, setName] = useState("");
  const [message, setMessage] = useState("");
  const [saved, setSaved] = useState(0);

  useEffect(() => {
    let current = true;
    searchPersons(query)
      .then((r) => current && setPeople(r.items))
      .catch((e) => current && setMessage(e.message));
    return () => { current = false; };
  }, [query, saved]);

  async function submit(e: FormEvent) {
    e.preventDefault();
    try {
      await registerPerson(ref, name);
      setRef("");
      setName("");
      setMessage("Registered");
      setSaved((n) => n + 1);
    } catch (err) {
      setMessage((err as Error).message);
    }
  }

  return (
    <main>
      <h1>People</h1>
      {canWrite && (
        <form onSubmit={submit}>
          <input placeholder="External reference" value={ref} onChange={(e) => setRef(e.target.value)} required />
          <input placeholder="Full name" value={name} onChange={(e) => setName(e.target.value)} required />
          <button>Register</button>
        </form>
      )}
      <p role="status">{message}</p>
      <input placeholder="Search by name" value={query} onChange={(e) => setQuery(e.target.value)} />
      <ul>
        {people.map((p) => (
          <li key={p.id}>{p.externalRef}: {p.fullName} ({p.status})</li>
        ))}
      </ul>
    </main>
  );
}