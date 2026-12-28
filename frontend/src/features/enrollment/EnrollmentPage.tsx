import { useState, type FormEvent } from "react";
import { request } from "../../shared/http";

type Enrollment = {
  id: string;
  personId: string;
  status: string;
  version: number;
  modalities: string[];
};

export default function EnrollmentPage() {
  const [personId, setPersonId] = useState("");
  const [basisId, setBasisId] = useState("");
  const [enrollment, setEnrollment] = useState<Enrollment | null>(null);
  const [message, setMessage] = useState("");

  async function recordBasis(e: FormEvent) {
    e.preventDefault();
    const form = e.currentTarget as HTMLFormElement;
    const data = new FormData(form);
    try {
      const result = await request<{ id: string }>(
        `/api/v1/persons/${personId}/legal-bases`,
        {
          method: "POST",
          body: JSON.stringify({
            basisType: data.get("basisType"),
            evidenceRef: data.get("evidenceRef"),
          }),
        },
      );
      setBasisId(result.id);
      setMessage("Legal basis recorded");
    } catch (err) {
      setMessage((err as Error).message);
    }
  }

  async function createEnrollment() {
    try {
      const result = await request<Enrollment>(
        `/api/v1/persons/${personId}/enrollments`,
        { method: "POST", body: JSON.stringify({ legalBasisId: basisId }) },
      );
      setEnrollment(result);
      setMessage("Draft enrollment created");
    } catch (err) {
      setMessage((err as Error).message);
    }
  }

  async function addSample(e: FormEvent) {
    e.preventDefault();
    if (!enrollment) return;
    const form = e.currentTarget as HTMLFormElement;
    const data = new FormData(form);
    const modality = data.get("modality") as string;
    const file = data.get("file") as File;
    const body = new FormData();
    body.set("modality", modality);
    body.set("file", file);
    if (modality === "FINGERPRINT") {
      body.set("fingerPosition", String(data.get("fingerPosition")));
      body.set("dpi", String(data.get("dpi")));
    }
    try {
      await request(`/api/v1/enrollments/${enrollment.id}/samples`, {
        method: "POST",
        body,
      });
      setMessage("Sample accepted");
    } catch (err) {
      setMessage((err as Error).message);
    }
  }

  async function activate() {
    if (!enrollment) return;
    try {
      const result = await request<Enrollment>(
        `/api/v1/enrollments/${enrollment.id}/activation`,
        { method: "POST", body: JSON.stringify({ version: enrollment.version }) },
      );
      setEnrollment(result);
      setMessage("Enrollment activated");
    } catch (err) {
      setMessage((err as Error).message);
    }
  }

  return (
    <section>
      <h2>Enrollment</h2>
      <input placeholder="Person ID" value={personId}
        onChange={(e) => setPersonId(e.target.value)} />
      <form onSubmit={recordBasis}>
        <select name="basisType">
          <option>CONSENT</option>
          <option>CONTRACT</option>
          <option>LEGAL_OBLIGATION</option>
        </select>
        <input name="evidenceRef" placeholder="Evidence reference" required />
        <button>Record legal basis</button>
      </form>
      {basisId && <button onClick={createEnrollment}>Create draft</button>}
      {enrollment && (
        <>
          <p>{enrollment.status} · version {enrollment.version}</p>
          <form onSubmit={addSample}>
            <select name="modality">
              <option>FACE</option>
              <option>FINGERPRINT</option>
            </select>
            <input name="file" type="file" required />
            <input name="fingerPosition" type="number" min="1" max="10"
              placeholder="Finger 1-10" />
            <input name="dpi" type="number" min="1" placeholder="DPI" />
            <button>Add sample</button>
          </form>
          <button onClick={activate}>Activate</button>
        </>
      )}
      <p role="status">{message}</p>
    </section>
  );
}
