// node app/build.cjs. Local upgrade APK uses the original prototype key.
// The Play bundle is unsigned so that only the publisher controls the upload key.
const fs = require('node:fs');
const path = require('node:path');
const {execFileSync} = require('node:child_process');
const unity = process.env.ProgramFiles + '/Unity/Hub/Editor/6000.3.25f1/Editor/Data/PlaybackEngines/AndroidPlayer';
const sdk = process.env.ANDROID_HOME || unity + '/SDK';
const tools = sdk + '/build-tools/36.0.0';
const jdk = process.env.JAVA_HOME || unity + '/OpenJDK';
const android = sdk + '/platforms/android-36/android.jar';
const bundletool = process.env.BUNDLETOOL || unity + '/Tools/bundletool-all-1.17.2.jar';
const key = process.env.LOCALAPPDATA + '/tutorial-recorder-prototype/debug.jks';
let src = path.join(__dirname,'src/main');
const checking=process.argv.includes('--checks');
const out = path.join(__dirname,'build');
fs.mkdirSync(out,{recursive:true});
const temp = fs.mkdtempSync(path.join(require('node:os').tmpdir(),'TutorialUs-'));
process.chdir(temp);
if(checking){
    const copy=path.join(temp,'src');
    fs.cpSync(src,copy,{recursive:true});
    src=copy;
    fs.copyFileSync(__dirname+'/Checks.java',src+'/java/Checks.java');
    const manifest=src+'/AndroidManifest.xml';
    const body=fs.readFileSync(manifest,'utf8')
        .replace('android:label="@string/app_name"', 'android:label="TutorialUs Checks"')
        .replace(/<intent-filter>[\s\S]*?<\/intent-filter>/, '')
        .replace('package="io.tutorialrecorder.prototype"','package="io.tutorialrecorder.prototype.checks"')
        .replaceAll('android:name=".','android:name="io.tutorialrecorder.prototype.')
        .replace('</manifest>','<instrumentation android:name="io.tutorialrecorder.prototype.Checks" android:targetPackage="io.tutorialrecorder.prototype.checks"/></manifest>');
    fs.writeFileSync(manifest,body);
}
function run(bin,...args){
    execFileSync(bin,args,{stdio:'inherit'});
}
const java = (...args)=>run(jdk+'/bin/java.exe',...args);
const jar = (...args)=>run(jdk+'/bin/jar.exe',...args);
const aapt = (...args)=>run(tools+'/aapt2.exe',...args);
const sign = (...args)=>java('-jar',tools+'/lib/apksigner.jar',...args);
for(const name of ['classes','module','module/dex']) fs.mkdirSync(name);
aapt('compile','--dir',src+'/res','-o','res.zip');
aapt('link','--proto-format','-I',android,'--manifest',src+'/AndroidManifest.xml','--custom-package','io.tutorialrecorder.prototype','--java','gen','-o','resources.zip','res.zip');
const sources = fs.readdirSync(src+'/java').filter(n=>n.endsWith('.java')).map(n=>src+'/java/'+n);
for(const name of ['Main','Capture','Sound','Editor','Exports','Session','Speech','Ui']) {
    if(!fs.existsSync(src+'/java/'+name+'.java'))throw Error('Missing '+name);
}
require('./package-assets.cjs')();
if(checking)fs.copyFileSync(out+'/whisper.cpp-1.8.3/samples/jfk.wav','module/assets/sample.wav');
const ocr=out+'/ocr/classes.jar';
run(jdk+'/bin/javac.exe','-encoding','UTF-8','--release','11','-classpath',android+path.delimiter+ocr,'-d','classes','gen/io/tutorialrecorder/prototype/R.java',...sources);
jar('cf','classes.jar','-C','classes','.');
if(!checking)fs.cpSync('classes',out+'/classes',{recursive:true});
java('-cp',tools+'/lib/d8.jar','com.android.tools.r8.D8','--min-api','29','--lib',android,'--output','module/dex','classes.jar',ocr);
aapt('link','-I',android,'--manifest',src+'/AndroidManifest.xml','-o','base.apk','res.zip');
jar('uf','base.apk','-C','module/dex','classes.dex','-C','module','lib','-C','module','assets');
run(tools+'/zipalign.exe','-f','-P','16','4','base.apk','aligned.apk');
sign('sign','--ks',key,'--ks-pass','pass:android','--v4-signing-enabled','false','--out','TutorialUs.apk','aligned.apk');
sign('verify','--verbose','TutorialUs.apk');
if(checking){fs.copyFileSync('TutorialUs.apk',out+'/Checks.apk');process.exit(0);}
fs.copyFileSync('TutorialUs.apk',out+'/TutorialUs.apk');
process.chdir('module');
jar('xf','../resources.zip');
fs.mkdirSync('manifest');
fs.renameSync('AndroidManifest.xml','manifest/AndroidManifest.xml');
jar('cMf','../base.zip','.');
process.chdir(temp);
java('-jar',bundletool,'build-bundle','--modules=base.zip','--output=TutorialUs.aab');
java('-jar',bundletool,'validate','--bundle=TutorialUs.aab');
fs.copyFileSync('TutorialUs.aab',out+'/TutorialUs-unsigned.aab');
console.log('Validated artifacts in',out);
