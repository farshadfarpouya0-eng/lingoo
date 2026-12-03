"use client";
import { useEffect, useState } from "react";
export default function LaunchExperience() {
 const [visible,setVisible]=useState(false);
 useEffect(()=>{
  const standalone=window.matchMedia("(display-mode: standalone)").matches || (navigator as Navigator & {standalone?:boolean}).standalone===true;
  const preview=new URLSearchParams(window.location.search).has("app-preview");
  if(!standalone&&!preview)return;
  setVisible(true);
  const timer=window.setTimeout(()=>setVisible(false),2300);
  return ()=>window.clearTimeout(timer);
 },[]);
 if(!visible)return null;
 return <div className="lingorain-launch" role="status" aria-label="Lingorain is getting ready">
  <div className="launch-orbit launch-orbit-one"/><div className="launch-orbit launch-orbit-two"/>
  <div className="launch-glow launch-glow-one"/><div className="launch-glow launch-glow-two"/>
  <div className="launch-content">
   <div className="launch-logo-wrap"><span className="launch-logo-halo"/><img className="launch-logo" src="/lingorain-new-logo.webp" alt="Lingorain"/></div>
   <p className="launch-kicker">YOUR SPACE TO GROW</p>
   <h1>Learn. Connect. <span>Grow.</span></h1>
   <p className="launch-subtitle">A little progress every day leads to big things.</p>
   <div className="launch-progress" aria-hidden="true"><span/></div>
   <p className="launch-caption">ENGLISH LEARNING · MADE PERSONAL</p>
  </div>
  <span className="launch-corner launch-corner-top">LINGORAIN</span><span className="launch-corner launch-corner-bottom">LEARN AT YOUR PACE</span>
 </div>;
}
