import { useEffect, useState, type FormEvent } from "react";
import PersonPage from "./features/person/PersonPage";
import { request } from "./shared/http";
import  UsersPage  from "./features/users/UsersPage";
import EnrollmentPage from "./features/enrollment/EnrollmentPage";
import VerificationPage from "./features/verification/VerificationPage";
import AuditPage from "./features/audit/AuditPage";
import MatcherHealthPage from "./features/matching/MatcherHealthPage";

type Me = { username: string; permissions: string[] };

export default function App() {
  const [me, setMe] = useState<Me | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    request<Me>("/api/v1/auth/me").then(setMe).catch(() => { });
  }, []);

  async function login(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const body = JSON.stringify(Object.fromEntries(new FormData(e.currentTarget)));
    try {
      setMe(await request<Me>("/api/v1/auth/login", { method: "POST", body }));
      setError("");
    } catch (err) {
      setError((err as Error).message);
    }
  }

  async function logout() {
    await request("/api/v1/auth/logout", { method: "POST" });
    setMe(null);
  }

  if (!me) {
    return (
      <form onSubmit={login}>
        <h1>BioFusion sign in</h1>
        <input name="username" placeholder="Username" required />
        <input name="password" type="password" placeholder="Password" required />
        <button>Sign in</button>
        <p role="alert">{error}</p>
      </form>
    );
  }
  return (
    <>
      <p>{me.username} <button onClick={logout}>Sign out</button></p>
      {me.permissions.includes("PERSON_READ") &&
        <PersonPage canWrite={me.permissions.includes("PERSON_WRITE")} />}
      {me.permissions.includes("ENROLLMENT_WRITE") && <EnrollmentPage />}
      {me.permissions.includes("VERIFY") && <VerificationPage />}
      {me.permissions.includes("AUDIT_READ") && <AuditPage />}
      {me.permissions.includes("MATCHER_HEALTH_READ") && <MatcherHealthPage />}
      {me.permissions.includes("USER_MANAGE") && <UsersPage />}
    </>
  );
}