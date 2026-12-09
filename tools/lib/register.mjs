// node --import ./lib/register.mjs <script>: browser globals + module hooks before any of the mod's code loads
import { register } from 'node:module';
import './browser-shim.mjs';

register('./hooks.mjs', import.meta.url);
