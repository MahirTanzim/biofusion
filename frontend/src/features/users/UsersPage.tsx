import { useEffect, useState, type FormEvent } from "react";
import { request } from "../../shared/http";

type User = { id: string; username: string; enabled: boolean; roles: string[] };
const ROLES = ["ADMIN", "ENROLLMENT_OPERATOR", "VERIFICATION_OPERATOR", "AUDITOR", "SUPPORT"];

export default function UsersPage() {
  const [users, setUsers] = useState<User[]>([]);
  const [message, setMessage] = useState("");

  const load = () =>
    request<User[]>("/api/v1/users").then(setUsers).catch((e) => setMessage(e.message));
  useEffect(() => { load(); }, []);

  async function create(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const form = e.currentTarget;
    const data = new FormData(form);
    try {
      await request("/api/v1/users", {
        method: "POST",
        body: JSON.stringify({
          username: data.get("username"),
          password: data.get("password"),
          roles: [data.get("role")],
        }),
      });
      form.reset();
      setMessage("User created");
      load();
    } catch (err) {
      setMessage((err as Error).message);
    }
  }

  async function toggle(u: User) {
    try {
      await request(`/api/v1/users/${u.id}`, {
        method: "PATCH",
        body: JSON.stringify({ enabled: !u.enabled }),
      });
      load();
    } catch (err) {
      setMessage((err as Error).message);
    }
  }

  return (
    <section>
      <h2>Users</h2>
      <form onSubmit={create}>
        <input name="username" placeholder="Username" required />
        <input name="password" type="password" placeholder="Password (12+)" minLength={12} required />
        <select name="role">{ROLES.map((r) => <option key={r}>{r}</option>)}</select>
        <button>Create</button>
      </form>
      <p role="status">{message}</p>
      <ul>
        {users.map((u) => (
          <li key={u.id}>
            {u.username} ({u.roles.join(", ")}){" "}
            <button onClick={() => toggle(u)}>{u.enabled ? "Disable" : "Enable"}</button>
          </li>
        ))}
      </ul>
    </section>
  );
}