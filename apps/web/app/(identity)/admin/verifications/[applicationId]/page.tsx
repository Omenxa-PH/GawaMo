import { Workspace } from "../../../../../src/features/identity/workspace";

export default async function Page({ params }: { params: Promise<{ applicationId: string }> }) {
  return <Workspace id={(await params).applicationId} />;
}
