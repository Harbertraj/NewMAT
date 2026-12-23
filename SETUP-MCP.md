# Claude Code setup for this project

Run these from the project folder.

## Figma (Figma-Context-MCP, server `figma-context`, configured in .mcp.json)
1. Needs Node.js. In Figma: Settings > Security > Personal access tokens. Give read access to File content and Dev resources.
2. Set the token in your shell, never in a file in this repo: `export FIGMA_API_KEY=...`
3. Run `claude`, approve `figma-context`, check `/mcp`, then ask it to read a Figma frame link.

## MagicPath (official plugin, enabled in .claude/settings.json)
1. `claude plugin marketplace add MagicPathAI/magicpath-agent-plugin`
2. `claude plugin install magicpath@magicpath --scope project`
3. In `claude`, open `/mcp`, choose magicpath, sign in with your MagicPath account (browser).

## Skills (.claude/skills, loaded automatically)
/design-audit  /design-ideate  /design-to-code  /design-qa

These are written for this project. They are not OpenAI's Codex "Product Design" plugin.
