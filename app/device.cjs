const fs=require('node:fs');
const {execFileSync}=require('node:child_process');
const sdk=process.env.ANDROID_HOME || process.env.ProgramFiles+'/Unity/Hub/Editor/6000.3.25f1/Editor/Data/PlaybackEngines/AndroidPlayer/SDK';
const adb=(...args)=>execFileSync(sdk+'/platform-tools/adb.exe',args,{maxBuffer:16*1024*1024});
const name='io.tutorialrecorder.prototype';
function screen(){
    const focus=adb('shell','dumpsys','window').toString().split('\n').find(line=>line.includes('mCurrentFocus='));
    if(!focus?.includes(name)){console.log('TutorialUs is not in the foreground');return;}
    const shot=adb('exec-out','screencap','-p');
    fs.writeFileSync(__dirname+'/build/phone.png',shot);
    console.log('Screen captured');
}
const wait=(ms)=>new Promise(done=>setTimeout(done,ms));
async function main(){
    const [action,...args]=process.argv.slice(2);
    if(action==='install'){
        const active=adb('shell','dumpsys','activity','services',name).toString();
        if(active.includes('ServiceRecord'))throw Error('Capture active');
        console.log(adb('install','--no-incremental','-r',__dirname+'/build/TutorialUs.apk').toString());
    }
    if(action==='launch'||action==='install'){
        console.log(adb('shell','am','start','-W','-n',name+'/.Main').toString());
        await wait(2400);
    }
    if(action==='tap'){
        const focus=adb('shell','dumpsys','window').toString().split('\n').find(line=>line.includes('mCurrentFocus='));
        if(!focus?.includes(name))throw Error('TutorialUs is not active');
        adb('shell','input','tap',...args);await wait(1200);
    }
    screen();
    const lines=adb('logcat','-d','-t','1800','AndroidRuntime:E','*:S').toString();
    if(lines.includes(name))console.log(lines.slice(-2200));
}
main();