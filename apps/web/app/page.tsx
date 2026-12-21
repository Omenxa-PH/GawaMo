import Image from "next/image";
import { Area, Masthead } from "../src/components/layout/brand";
import { Icon } from "../src/components/ui/icon";

const questions = [
  ["Where will GawaMo be available?", "The pilot will start in Cabuyao, Laguna, for residential services."],
  ["What services are planned?", "The pilot focuses on home cleaning, aircon cleaning, routine plumbing and electrical work. Listings will depend on which providers are available."],
  ["Can I request a booking now?", "Bookings aren’t open yet. Check this page again for available listings before making plans."],
  ["Does GawaMo handle emergencies?", "No. For immediate danger, contact local emergency services. Don’t wait for a service booking."],
];

export default function Home() {
  return (
    <>
      <Masthead><div className="row"><Area>Cabuyao, Laguna</Area><a href="/login">Log in</a></div></Masthead>
      <main id="content" tabIndex={-1}>
        <div className="wrap hero">
          <div className="intro">
            <span className="eyebrow"><Icon name="clock" /> Bookings not yet open</span>
            <h1>Home services <br />in Cabuyao</h1>
            <p>There are no service listings yet. You’ll find local providers here when bookings open.</p>
            <a className="button" href="#pilot">About the pilot <Icon name="down" /></a>
          </div>
          <Image className="hero-photo" src="/sweeping.webp" alt="Sweeping a wooden floor with a brush and dustpan"
            width={1200} height={900} unoptimized preload />
        </div>
        <section className="questions" aria-labelledby="pilot">
          <div className="wrap split">
            <h2 id="pilot" tabIndex={-1}>Common questions</h2>
            <div>
              {questions.map(([question, answer]) => (
                <details key={question}>
                  <summary>{question}<Icon name="plus" /></summary>
                  <p>{answer}</p>
                </details>
              ))}
            </div>
          </div>
        </section>
      </main>
    </>
  );
}
