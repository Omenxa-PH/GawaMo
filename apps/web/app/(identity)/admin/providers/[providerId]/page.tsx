import { Workspace } from "../../../../../src/features/identity/workspace";

export default async function Page({ params }: { params: Promise<{ providerId: string }> }) {
  return <Workspace id={(await params).providerId} />;
}
