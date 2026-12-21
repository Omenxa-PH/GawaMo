import { Workspace } from "../../../../src/features/identity/workspace";

export default async function Page({ params }: { params: Promise<{ conversationId: string }> }) {
  return <Workspace id={(await params).conversationId} />;
}